/**
 * Conversão do histórico da Brapi nas velas que a `updateCandlesticks` grava
 * e devolve. Fica separada da função para ser testada sem o SDK do Firebase.
 */

/**
 * @param {Array<Object>} history `historicalDataPrice` da resposta da Brapi,
 * com `date` em segundos.
 * @param {number} fetchedAt instante da consulta à Brapi, em ms epoch. Vai em
 * toda vela: a última da série pode ter sido lida com o período ainda aberto,
 * e é por esse carimbo que o app sabe se precisa buscá-la de novo depois do
 * fechamento.
 * @return {Array<Object>} velas `{time, open, high, low, close, volume,
 * fetchedAt}`, com `time` em ms epoch, que é a unidade do app.
 */
function toCandlesticks(history, fetchedAt) {
  return history.map((candle) => ({
    time: candle.date * 1000,
    open: candle.open,
    high: candle.high,
    low: candle.low,
    close: candle.close,
    volume: candle.volume,
    fetchedAt,
  }));
}

const PRICE_FIELDS = ["open", "high", "low", "close"];

/**
 * Se o item convertido (`toCandlesticks`) é vela: data válida e os quatro
 * preços em número. A Brapi manda alguns ETFs de renda fixa no `1d` e no
 * `1wk` com `open: null` em todos os itens, e uma vela sem abertura não serve
 * aos detectores. O `volume` é opcional, como no app.
 *
 * @param {Object} candle item de `toCandlesticks`.
 * @return {boolean} se o item pode ser gravado e devolvido como vela.
 */
function isCandle(candle) {
  return Number.isFinite(candle.time) && candle.time > 0 &&
    PRICE_FIELDS.every((field) => Number.isFinite(candle[field]));
}

/**
 * Início da janela que a resposta cobre: o menor `time` válido entre os
 * itens, em ms epoch. Item sem data válida (`time` 0 ou `NaN`) não conta,
 * para não alargar a janela até o começo da série. O item com data e sem
 * preço conta: a resposta cobre aquele horário, mesmo sem vela nele.
 *
 * @param {Array<Object>} candlesticks itens da resposta (`toCandlesticks`).
 * @return {?number} o início da janela, ou `null` sem nenhuma data válida.
 */
function findWindowStart(candlesticks) {
  const times = candlesticks
      .map((candle) => candle.time)
      .filter((time) => Number.isFinite(time) && time > 0);
  return times.length === 0 ? null : Math.min(...times);
}

/**
 * Documentos da série no Firestore que a resposta da Brapi não trouxe de
 * novo, para a `updateCandlesticks` apagá-los. A Brapi pode retirar uma vela
 * que já devolveu: no range de 3 meses, a última vela do intradiário é
 * transitória, com o horário da última cotação, os quatro preços iguais e
 * volume 0 (durante o pregão, fora da hora cheia; depois do fechamento, às
 * 17:00, com o preço de fechamento). Durante o pregão, ela some já da
 * resposta seguinte; a das 17:00, no pregão seguinte. Sem a remoção, cada
 * releitura deixaria uma dessas velas no meio da série.
 *
 * O horário cujo item a Brapi mandou sem preço também sai, porque a chamada
 * não grava vela nele (`isCandle`): é como o documento gravado com
 * `open: null` antes do descarte deixa o Firestore.
 *
 * Documento gravado por uma leitura igual ou mais nova que esta fica: é o de
 * uma chamada simultânea para o mesmo par, que terminou antes e pode ter
 * trazido uma vela que esta leitura ainda não viu.
 *
 * @param {Array<{time: number, fetchedAt: ?number}>} existing documentos já
 * gravados na janela da resposta, com `time` e `fetchedAt` em ms epoch. Os
 * demais campos voltam como vieram.
 * @param {Array<Object>} candlesticks velas que a chamada grava, só as que
 * passam em `isCandle`.
 * @param {number} fetchedAt instante da consulta desta chamada à Brapi.
 * @return {Array<Object>} os itens de `existing` que a resposta não trouxe e
 * que vieram de uma leitura mais antiga que esta, ou sem carimbo.
 */
function findStaleDocs(existing, candlesticks, fetchedAt) {
  const returned = new Set(candlesticks.map((candle) => candle.time));
  return existing.filter((doc) =>
    !returned.has(doc.time) && !(doc.fetchedAt >= fetchedAt));
}

module.exports = {toCandlesticks, isCandle, findWindowStart, findStaleDocs};
