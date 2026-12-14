/**
 * Cota diária de chamadas por usuário da `updateCandlesticks` e teto diário
 * de consultas à Brapi, comum às duas funções. Fica separada das funções para
 * ser testada sem o SDK do Firebase.
 */

/**
 * Chamadas por usuário por dia (UTC). O app só chama a função para o par de
 * ativo e tempo sem velas do dia no Room nem no Firestore, um par por vez, e
 * o Firestore é compartilhado. A chamada conta antes de ir à Brapi, então a
 * que falha na Brapi também gasta cota. A exceção é a recusa do tempo fora
 * do plano do token, que a função devolve até `DAILY_REFUND_LIMIT`
 * (`refundQuota`): ela nunca chega ao Firestore e se repetiria a cada
 * abertura do app. Quem passa do limite recebe a recusa com o prazo até a
 * cota virar (`quotaRefusalDetails`) e fica com as velas que o app já tem.
 */
const DAILY_CALL_LIMIT = 300;

/**
 * Devoluções por usuário por dia (UTC). Cada recusa por plano passa pela
 * Brapi com o token da função; sem teto, quem repete a chamada recusada
 * consultaria a Brapi sem limite. Passado o teto, a recusa conta na cota como
 * as demais falhas, e cada usuário fica com no máximo a soma dos dois tetos
 * de consultas à Brapi por dia.
 */
const DAILY_REFUND_LIMIT = 100;

/**
 * Consultas à Brapi por dia (UTC), somando todos os usuários e as duas
 * funções: cada chamada da `updateCandlesticks` e cada página do
 * `/quote/list` da `listAssets`. O plano gratuito do token libera 1.000
 * consultas em qualquer janela de 30 dias, e uma janela alcança até 31 dias
 * UTC: com 32 por dia, ela não passa de 992, e as consultas não acabam antes
 * de a janela andar. Ao mudar o plano, recalcular: cota da janela ÷ 31.
 * Consultas feitas com o mesmo token fora das funções, como as medições da
 * bancada, gastam a cota do plano sem passar por este contador.
 */
const BRAPI_DAILY_LIMIT = 32;

/**
 * Valor de `details.reason` no `HttpsError` da recusa por cota. O app
 * compara com a mesma constante em `DailyQuota.kt`.
 */
const DAILY_QUOTA_REASON = "daily-quota";

const ONE_DAY_MS = 24 * 60 * 60 * 1000;

/**
 * @param {Date} now instante da chamada.
 * @return {string} dia em UTC, no formato `AAAA-MM-DD`.
 */
function utcDay(now) {
  return now.toISOString().slice(0, 10);
}

/**
 * @param {string} day dia em UTC, no formato `AAAA-MM-DD`.
 * @return {Date} meia-noite UTC seguinte ao dia, quando o documento da cota
 * daquele dia pode ser apagado.
 */
function expireAtFor(day) {
  return new Date(Date.parse(`${day}T00:00:00Z`) + ONE_DAY_MS);
}

/**
 * @param {Object} state documento do dia em `rate_limits/{uid}`.
 * @return {number} devoluções já feitas no dia; contagem ausente ou
 * malformada conta como zero.
 */
function refundsOf(state) {
  const refunded = state.refunded;
  return Number.isInteger(refunded) && refunded >= 0 ? refunded : 0;
}

/**
 * Decide se mais uma chamada cabe na cota do dia e calcula o documento a
 * gravar em `rate_limits/{uid}`.
 *
 * @param {*} state documento atual, ou `undefined` se ainda não existe. Dia
 * diferente do de hoje ou contagem malformada contam como zero.
 * @param {Date} now instante da chamada.
 * @param {number} limit chamadas permitidas por dia.
 * @return {{allowed: boolean, next: ?{day: string, count: number,
 * expireAt: Date, refunded: (number|undefined)}}} `next` é o documento a
 * gravar, ou `null` quando a chamada é recusada e nada muda. `expireAt` é a
 * meia-noite UTC seguinte, campo da política de TTL que apaga o documento
 * depois que o dia acaba. `refunded`, as devoluções do dia (`refundQuota`),
 * segue no documento enquanto o dia não vira; sem devolução, fica de fora.
 */
function consumeQuota(state, now, limit = DAILY_CALL_LIMIT) {
  const day = utcDay(now);
  const sameDay = state !== null && typeof state === "object" &&
    state.day === day && Number.isInteger(state.count) && state.count >= 0;
  const count = sameDay ? state.count : 0;
  if (count >= limit) return {allowed: false, next: null};
  const next = {day, count: count + 1, expireAt: expireAtFor(day)};
  const refunded = sameDay ? refundsOf(state) : 0;
  if (refunded > 0) next.refunded = refunded;
  return {allowed: true, next};
}

/**
 * Decide se mais uma chamada da `updateCandlesticks` cabe na cota do usuário
 * e no teto comum de consultas à Brapi, e calcula os dois documentos a
 * gravar. A chamada só conta se couber nos dois: a recusa de um deles não
 * muda nenhum documento.
 *
 * @param {*} userState documento atual de `rate_limits/{uid}`, ou
 * `undefined` se não existe.
 * @param {*} globalState documento atual de `rate_limits/global`, ou
 * `undefined` se não existe.
 * @param {Date} now instante da chamada.
 * @param {number} userLimit chamadas permitidas por usuário por dia.
 * @param {number} globalLimit consultas à Brapi permitidas por dia, somando
 * todos.
 * @return {{allowed: boolean, refusedBy: ?string, user: ?Object,
 * global: ?Object}} `refusedBy` é `"user"` quando a cota do usuário acabou,
 * `"global"` quando o teto comum acabou e `null` quando a chamada passa;
 * `user` e `global` são os documentos a gravar (`consumeQuota`), ou `null`
 * na recusa. Com as duas esgotadas, a recusa é do usuário.
 */
function reserveQuotas(userState, globalState, now,
    userLimit = DAILY_CALL_LIMIT, globalLimit = BRAPI_DAILY_LIMIT) {
  const user = consumeQuota(userState, now, userLimit);
  if (!user.allowed) {
    return {allowed: false, refusedBy: "user", user: null, global: null};
  }
  const global = consumeQuota(globalState, now, globalLimit);
  if (!global.allowed) {
    return {allowed: false, refusedBy: "global", user: null, global: null};
  }
  return {allowed: true, refusedBy: null, user: user.next, global: global.next};
}

/**
 * O teto comum de consultas à Brapi do dia acabou, e a página do
 * `/quote/list` não foi pedida. A `listAssets` a traduz na recusa por cota
 * (`quotaRefusalDetails`).
 */
class BrapiLimitError extends Error {
  /** Cria a recusa. */
  constructor() {
    super("Teto diário de consultas à Brapi atingido");
    this.name = "BrapiLimitError";
  }
}

/**
 * Desfaz uma chamada reservada por `consumeQuota`, para a recusa que não
 * deve contar na cota.
 *
 * @param {*} state documento atual de `rate_limits/{uid}`, ou `undefined` se
 * não existe.
 * @param {string} day dia da reserva, em UTC (`utcDay`).
 * @param {number} limit devoluções permitidas por dia.
 * @return {?{day: string, count: number, refunded: number, expireAt: Date}}
 * o documento a gravar, com uma chamada a menos e uma devolução a mais, ou
 * `null` quando não há o que devolver: o documento é de outro dia (a reserva
 * ficou na cota de um dia que já acabou, e a do dia novo não pode ser
 * descontada), a contagem é zero, o teto de devoluções do dia já foi
 * atingido ou o documento está malformado ou ausente.
 */
function refundQuota(state, day, limit = DAILY_REFUND_LIMIT) {
  const sameDay = state !== null && typeof state === "object" &&
    state.day === day && Number.isInteger(state.count) && state.count > 0;
  if (!sameDay) return null;
  const refunded = refundsOf(state);
  if (refunded >= limit) return null;
  return {
    day,
    count: state.count - 1,
    refunded: refunded + 1,
    expireAt: expireAtFor(day),
  };
}

/**
 * `details` da recusa por cota, para o app não chamar a função de novo até a
 * cota virar. O prazo vai em duração, não em instante: o app o conta no
 * relógio do aparelho, e a diferença entre esse relógio e o do servidor não
 * entra.
 *
 * @param {Date} now instante em que a cota foi conferida.
 * @return {{reason: string, retryAfterMs: number}} o motivo
 * (`DAILY_QUOTA_REASON`) e os ms até a meia-noite UTC seguinte, quando a
 * contagem do dia zera.
 */
function quotaRefusalDetails(now) {
  return {
    reason: DAILY_QUOTA_REASON,
    retryAfterMs: expireAtFor(utcDay(now)).getTime() - now.getTime(),
  };
}

module.exports = {
  DAILY_CALL_LIMIT,
  DAILY_REFUND_LIMIT,
  BRAPI_DAILY_LIMIT,
  DAILY_QUOTA_REASON,
  BrapiLimitError,
  utcDay,
  consumeQuota,
  reserveQuotas,
  refundQuota,
  quotaRefusalDetails,
};
