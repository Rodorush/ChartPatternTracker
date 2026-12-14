const {onCall, HttpsError} = require("firebase-functions/v2/https");
const {defineSecret} = require("firebase-functions/params");
const logger = require("firebase-functions/logger");
const admin = require("firebase-admin");
const axios = require("axios");
const {findInvalidField} = require("./validation");
const {
  utcDay,
  consumeQuota,
  refundQuota,
  quotaRefusalDetails,
} = require("./rateLimit");
const {PLAN_INTERVAL_REASON, isIntervalNotInPlan} = require("./brapiError");
const {
  toCandlesticks,
  isCandle,
  findWindowStart,
  findStaleDocs,
} = require("./candles");

admin.initializeApp();

/**
 * Token da Brapi da função, guardado no Secret Manager. É criado fora do
 * código, com `firebase functions:secrets:set BRAPI_TOKEN`, e precisa existir
 * antes do deploy da função.
 */
const BRAPI_TOKEN = defineSecret("BRAPI_TOKEN");

/**
 * Opções da função. `maxInstances` é o teto de instâncias simultâneas; o de
 * chamadas simultâneas é ele vezes a concorrência por instância. O app faz
 * uma chamada por vez por usuário. `secrets` dá à função acesso ao token.
 */
const OPTIONS = {maxInstances: 5, secrets: [BRAPI_TOKEN]};

/**
 * Conta mais uma chamada do usuário em `rate_limits/{uid}`, numa transação,
 * pela cota de `rateLimit.js`. O documento só existe para a função: o
 * cliente não o lê nem grava (`firestore.rules`).
 *
 * @param {string} uid usuário autenticado da chamada.
 * @return {Promise<{allowed: boolean, day: string, at: Date}>} se a chamada
 * cabe na cota, o dia em que foi contada, que `releaseCall` recebe para
 * desfazê-la, e o instante da conferência, de que sai o prazo da recusa.
 */
async function reserveCall(uid) {
  const db = admin.firestore();
  const ref = db.collection("rate_limits").doc(uid);
  return db.runTransaction(async (tx) => {
    const now = new Date();
    const snapshot = await tx.get(ref);
    const {allowed, next} = consumeQuota(snapshot.data(), now);
    if (allowed) tx.set(ref, next);
    return {allowed, day: utcDay(now), at: now};
  });
}

/**
 * Desfaz em `rate_limits/{uid}`, numa transação, a chamada que `reserveCall`
 * contou (`refundQuota`). Não desconta nada se o dia da cota já virou ou se
 * o teto de devoluções do dia (`DAILY_REFUND_LIMIT`) já foi atingido.
 *
 * @param {string} uid usuário autenticado da chamada.
 * @param {string} day dia em que a chamada foi contada.
 * @return {Promise<boolean>} se a chamada foi devolvida.
 */
async function releaseCall(uid, day) {
  const db = admin.firestore();
  const ref = db.collection("rate_limits").doc(uid);
  return db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const next = refundQuota(snapshot.data(), day);
    if (next) tx.set(ref, next);
    return next !== null;
  });
}

/**
 * Documentos da série gravados do início da janela da resposta em diante que
 * a chamada não grava de novo (`findStaleDocs`). A consulta lê só `time` e
 * `fetchedAt`, mas cada documento da janela conta como uma leitura.
 *
 * @param {Object} series subcoleção `candlesticks/{ticker}/{timeframe}`.
 * @param {?number} windowStart início da janela (`findWindowStart`), em ms
 * epoch; `null` quando a resposta não tem item com data válida, e então nada
 * é apagado.
 * @param {Array<Object>} candlesticks velas que a chamada grava.
 * @param {number} fetchedAt instante da consulta desta chamada à Brapi.
 * @return {Promise<Array<{ref: Object, time: number}>>} os documentos a
 * apagar.
 */
async function findStaleInWindow(series, windowStart, candlesticks, fetchedAt) {
  if (windowStart === null) return [];
  const snapshot = await series
      .where("time", ">=", windowStart)
      .select("time", "fetchedAt")
      .get();
  const existing = snapshot.docs.map((doc) => ({
    ref: doc.ref,
    time: doc.get("time"),
    fetchedAt: doc.get("fetchedAt"),
  }));
  return findStaleDocs(existing, candlesticks, fetchedAt);
}

/**
 * Busca na Brapi as velas dos últimos 3 meses de um ativo, grava em
 * `candlesticks/{ticker}/{timeframe}` e devolve a lista ao app. Cada vela
 * leva `fetchedAt`, o instante da consulta (`candles.js`): a Brapi devolve a
 * vela do período em andamento, e a chamada regrava os 3 meses, então só ela
 * pode estar parcial. No intradiário, ela é a penúltima: a última é a vela
 * transitória.
 *
 * Item sem data válida ou sem um dos quatro preços não é vela (`isCandle`):
 * não é gravado nem devolvido, e o descarte vai para o log como aviso. Para
 * o par cujos itens vêm todos assim, como alguns ETFs de renda fixa no `1d`
 * e no `1wk`, com `open: null`, a resposta é a lista vazia.
 *
 * A resposta substitui no Firestore a janela que cobre, do primeiro item com
 * data válida em diante: os documentos que a chamada não grava de novo são
 * apagados no mesmo batch (`findStaleDocs`), como a vela transitória do fim
 * do intradiário, que a Brapi retira depois, e o horário cujo item veio sem
 * preço. O documento gravado por uma chamada mais nova fica. A resposta sem
 * nenhum item não grava nem apaga nada.
 *
 * Só atende usuário logado e só aceita `ticker` e `timeframe` válidos
 * (ver `validation.js`). Cada usuário tem uma cota diária de chamadas
 * (`rateLimit.js`); acima dela, a função recusa com `resource-exhausted`
 * antes de chamar a Brapi, com `details.reason` igual a `DAILY_QUOTA_REASON`
 * e `details.retryAfterMs`, os ms até a cota virar, para o app não chamar de
 * novo antes disso (`quotaRefusalDetails`). Quando a Brapi recusa o
 * intervalo porque o plano do token não o libera (`brapiError.js`), a função
 * devolve a chamada à cota, até o teto de devoluções do dia (`releaseCall`),
 * e responde `failed-precondition` com `details.reason` igual a
 * `PLAN_INTERVAL_REASON`, para o app tratar a recusa como esperada; os
 * demais erros saem como `internal` e contam na cota. O token da Brapi é o
 * da função, lido do segredo `BRAPI_TOKEN`; o `brapiToken` que um app antigo
 * ainda mande no payload é ignorado. O token nunca vai para o log: nem o
 * payload, nem o objeto de erro do axios, que carrega o token nos parâmetros
 * da requisição.
 */
exports.updateCandlesticks = onCall(OPTIONS, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required");
  }

  const params = request.data;
  const invalidField = findInvalidField(params);
  if (invalidField) {
    logger.warn("Entrada recusada", {campo: invalidField});
    throw new HttpsError("invalid-argument", `Invalid ${invalidField}`);
  }
  const {ticker, timeframe} = params;

  let reservation;
  try {
    reservation = await reserveCall(request.auth.uid);
  } catch (error) {
    logger.error("Erro ao reservar a cota", {
      ticker,
      timeframe,
      mensagem: error.message,
    });
    throw new HttpsError("internal", "Failed to reserve quota");
  }
  if (!reservation.allowed) {
    logger.warn("Cota diária esgotada", {ticker, timeframe});
    throw new HttpsError(
        "resource-exhausted",
        "Daily call limit reached",
        quotaRefusalDetails(reservation.at),
    );
  }

  try {
    // Antes da consulta: o carimbo nunca fica à frente do dado que acompanha.
    const fetchedAt = Date.now();
    const response = await axios.get(`https://brapi.dev/api/quote/${ticker}`, {
      params: {
        range: "3mo",
        interval: timeframe,
        token: BRAPI_TOKEN.value(),
      },
    });

    const history = response.data.results[0].historicalDataPrice;
    const items = toCandlesticks(history, fetchedAt);
    const candlesticks = items.filter(isCandle);
    if (candlesticks.length < items.length) {
      logger.warn("Itens da Brapi sem vela válida descartados", {
        ticker,
        timeframe,
        descartados: items.length - candlesticks.length,
        total: items.length,
      });
    }

    const series = admin.firestore()
        .collection("candlesticks")
        .doc(ticker)
        .collection(timeframe);
    const stale = await findStaleInWindow(
        series, findWindowStart(items), candlesticks, fetchedAt);

    const batch = admin.firestore().batch();
    candlesticks.forEach((candle) => {
      batch.set(series.doc(candle.time.toString()), candle);
    });
    stale.forEach((doc) => batch.delete(doc.ref));
    await batch.commit();

    logger.info("Velas gravadas", {
      ticker,
      timeframe,
      total: candlesticks.length,
      apagadas: stale.length,
    });
    return candlesticks;
  } catch (error) {
    // Só campos escolhidos: o objeto de erro do axios leva o token em
    // `config.params`, e o corpo da resposta não é nosso para garantir
    // que não o repita. Da Brapi entra só o texto de `message`.
    const status = error.response ? error.response.status : undefined;
    const body = error.response ? error.response.data : undefined;
    if (isIntervalNotInPlan(status, body)) {
      let cotaDevolvida = false;
      try {
        cotaDevolvida = await releaseCall(request.auth.uid, reservation.day);
      } catch (releaseError) {
        // A recusa segue para o app; só a cota fica gasta.
        logger.error("Erro ao devolver a cota", {
          ticker,
          timeframe,
          mensagem: releaseError.message,
        });
      }
      logger.warn("Intervalo fora do plano do token", {
        ticker,
        timeframe,
        cotaDevolvida,
      });
      throw new HttpsError(
          "failed-precondition",
          "Interval not available in the Brapi plan",
          {reason: PLAN_INTERVAL_REASON},
      );
    }
    const brapiMessage = body && typeof body.message === "string" ?
      body.message.slice(0, 200) : undefined;
    logger.error("Erro ao atualizar candlesticks", {
      ticker,
      timeframe,
      mensagem: error.message,
      status,
      brapi: brapiMessage,
    });
    throw new HttpsError(
        "internal",
        `Failed to update candlesticks: ${error.message}`,
    );
  }
});
