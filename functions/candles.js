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

/**
 * Documentos da série no Firestore que a resposta da Brapi não trouxe de
 * novo, para a `updateCandlesticks` apagá-los. A Brapi pode retirar uma vela
 * que já devolveu: no intradiário, depois do fechamento, ela devolve uma vela
 * das 17:00 com os quatro preços iguais ao fechamento e volume 0, e a retira
 * quando o pregão seguinte começa. Sem a remoção, essa vela ficaria para
 * sempre no meio da série.
 *
 * @param {Array<{time: number}>} existing documentos já gravados na janela da
 * resposta, do horário da primeira vela dela em diante, com `time` em ms
 * epoch. Os demais campos voltam como vieram.
 * @param {Array<Object>} candlesticks velas da resposta (`toCandlesticks`).
 * @return {Array<Object>} os itens de `existing` cujo `time` não está entre
 * as velas da resposta.
 */
function findStaleDocs(existing, candlesticks) {
  const returned = new Set(candlesticks.map((candle) => candle.time));
  return existing.filter((doc) => !returned.has(doc.time));
}

module.exports = {toCandlesticks, findStaleDocs};
