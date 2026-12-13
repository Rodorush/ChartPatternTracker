/**
 * Cota diária de chamadas por usuário da `updateCandlesticks`. Fica separada
 * da função para ser testada sem o SDK do Firebase.
 */

/**
 * Chamadas por usuário por dia (UTC). O app só chama a função para o par de
 * ativo e tempo sem velas do dia no Room nem no Firestore, um par por vez, e
 * o Firestore é compartilhado. A chamada conta antes de ir à Brapi, então a
 * que falha na Brapi também gasta cota. A exceção é a recusa do tempo fora
 * do plano do token, que a função devolve (`refundQuota`): ela nunca chega
 * ao Firestore e se repetiria a cada abertura do app. Quem passa do limite
 * continua com dados, porque o app busca direto na Brapi quando a função
 * recusa.
 */
const DAILY_CALL_LIMIT = 300;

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
 * Decide se mais uma chamada cabe na cota do dia e calcula o documento a
 * gravar em `rate_limits/{uid}`.
 *
 * @param {*} state documento atual, ou `undefined` se ainda não existe. Dia
 * diferente do de hoje ou contagem malformada contam como zero.
 * @param {Date} now instante da chamada.
 * @param {number} limit chamadas permitidas por dia.
 * @return {{allowed: boolean, next: ?{day: string, count: number,
 * expireAt: Date}}} `next` é o documento a gravar, ou `null` quando a
 * chamada é recusada e nada muda. `expireAt` é a meia-noite UTC seguinte,
 * campo da política de TTL que apaga o documento depois que o dia acaba.
 */
function consumeQuota(state, now, limit = DAILY_CALL_LIMIT) {
  const day = utcDay(now);
  const sameDay = state !== null && typeof state === "object" &&
    state.day === day && Number.isInteger(state.count) && state.count >= 0;
  const count = sameDay ? state.count : 0;
  if (count >= limit) return {allowed: false, next: null};
  const next = {day, count: count + 1, expireAt: expireAtFor(day)};
  return {allowed: true, next};
}

/**
 * Desfaz uma chamada reservada por `consumeQuota`, para a recusa que não
 * deve contar na cota.
 *
 * @param {*} state documento atual de `rate_limits/{uid}`, ou `undefined` se
 * não existe.
 * @param {string} day dia da reserva, em UTC (`utcDay`).
 * @return {?{day: string, count: number, expireAt: Date}} o documento a
 * gravar, com uma chamada a menos, ou `null` quando não há o que devolver: o
 * documento é de outro dia (a reserva ficou na cota de um dia que já acabou,
 * e a do dia novo não pode ser descontada), a contagem é zero ou o documento
 * está malformado ou ausente.
 */
function refundQuota(state, day) {
  const sameDay = state !== null && typeof state === "object" &&
    state.day === day && Number.isInteger(state.count) && state.count > 0;
  if (!sameDay) return null;
  return {day, count: state.count - 1, expireAt: expireAtFor(day)};
}

module.exports = {
  DAILY_CALL_LIMIT,
  utcDay,
  consumeQuota,
  refundQuota,
};
