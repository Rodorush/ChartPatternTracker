/**
 * Lado Firestore das cotas de `rateLimit.js`: a cota de cada usuário em
 * `rate_limits/{uid}` e o teto comum de consultas à Brapi em
 * `rate_limits/global`. Os documentos só existem para as funções: o cliente
 * não os lê nem grava (`firestore.rules`), e a política de TTL em `expireAt`
 * (`firestore.indexes.json`) os apaga depois que o dia acaba.
 */
const admin = require("firebase-admin");
const {
  BRAPI_DAILY_LIMIT,
  utcDay,
  consumeQuota,
  reserveQuotas,
  refundQuota,
} = require("./rateLimit");

/**
 * Id do documento do teto comum em `rate_limits`. Não colide com o uid, que
 * o Firebase Auth gera com 28 letras e dígitos.
 */
const GLOBAL_DOC_ID = "global";

const COLLECTION = "rate_limits";

/**
 * Conta mais uma chamada da `updateCandlesticks` na cota do usuário e no
 * teto comum, na mesma transação (`reserveQuotas`).
 *
 * @param {string} uid usuário autenticado da chamada.
 * @return {Promise<{allowed: boolean, refusedBy: ?string, day: string,
 * at: Date}>} se a chamada cabe nas duas, qual recusou (`reserveQuotas`), o
 * dia em que foi contada, que `releaseCall` recebe para desfazê-la, e o
 * instante da conferência, de que sai o prazo da recusa.
 */
async function reserveCall(uid) {
  const db = admin.firestore();
  const userRef = db.collection(COLLECTION).doc(uid);
  const globalRef = db.collection(COLLECTION).doc(GLOBAL_DOC_ID);
  return db.runTransaction(async (tx) => {
    const now = new Date();
    const [userSnapshot, globalSnapshot] =
      await tx.getAll(userRef, globalRef);
    const result = reserveQuotas(
        userSnapshot.data(), globalSnapshot.data(), now);
    if (result.allowed) {
      tx.set(userRef, result.user);
      tx.set(globalRef, result.global);
    }
    return {
      allowed: result.allowed,
      refusedBy: result.refusedBy,
      day: utcDay(now),
      at: now,
    };
  });
}

/**
 * Desfaz na cota do usuário, numa transação, a chamada que `reserveCall`
 * contou (`refundQuota`). Não desconta nada se o dia da cota já virou ou se
 * o teto de devoluções do dia (`DAILY_REFUND_LIMIT`) já foi atingido. O teto
 * comum não é devolvido: a consulta recusada passou pela Brapi do mesmo
 * jeito.
 *
 * @param {string} uid usuário autenticado da chamada.
 * @param {string} day dia em que a chamada foi contada.
 * @return {Promise<boolean>} se a chamada foi devolvida.
 */
async function releaseCall(uid, day) {
  const db = admin.firestore();
  const ref = db.collection(COLLECTION).doc(uid);
  return db.runTransaction(async (tx) => {
    const snapshot = await tx.get(ref);
    const next = refundQuota(snapshot.data(), day);
    if (next) tx.set(ref, next);
    return next !== null;
  });
}

/**
 * Conta mais uma consulta à Brapi no teto comum, numa transação, para a
 * página do `/quote/list` da `listAssets`.
 *
 * @return {Promise<boolean>} se a consulta cabe no teto.
 */
async function reserveBrapiRequest() {
  const db = admin.firestore();
  const ref = db.collection(COLLECTION).doc(GLOBAL_DOC_ID);
  return db.runTransaction(async (tx) => {
    const now = new Date();
    const snapshot = await tx.get(ref);
    const {allowed, next} =
      consumeQuota(snapshot.data(), now, BRAPI_DAILY_LIMIT);
    if (allowed) tx.set(ref, next);
    return allowed;
  });
}

module.exports = {reserveCall, releaseCall, reserveBrapiRequest};
