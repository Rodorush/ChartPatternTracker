/**
 * Cota diária de chamadas por usuário da `updateCandlesticks`. Fica separada
 * da função para ser testada sem o SDK do Firebase.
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
  DAILY_QUOTA_REASON,
  utcDay,
  consumeQuota,
  refundQuota,
  quotaRefusalDetails,
};
