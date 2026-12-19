const {onCall, HttpsError} = require("firebase-functions/v2/https");
const logger = require("firebase-functions/logger");
const axios = require("axios");
const {BRAPI_TOKEN} = require("./secrets");
const {BrapiLimitError, quotaRefusalDetails} = require("./rateLimit");
const {reserveBrapiRequest} = require("./quotaStore");
const {
  QUOTE_LIST_PAGE_LIMIT,
  LIST_CACHE_TTL_MS,
  LIST_RETRY_MS,
  fetchAllQuotePages,
  toListResponse,
  createListCache,
} = require("./quoteList");

/** Opções da função, com o mesmo teto de instâncias da `updateCandlesticks`. */
const OPTIONS = {maxInstances: 5, secrets: [BRAPI_TOKEN]};

/**
 * Prazo de cada página na Brapi, em ms, contado do início da requisição.
 * Sem ele, uma resposta que não chega deixaria a busca em curso para sempre,
 * e toda chamada seguinte da instância esperaria por ela (`createListCache`).
 * Com as 2 páginas de hoje, a busca cabe nos 60 s da função.
 */
const BRAPI_PAGE_TIMEOUT_MS = 15 * 1000;

/**
 * Status e mensagem da Brapi de uma falha do axios. Só campos escolhidos: o
 * objeto de erro leva o token no cabeçalho da requisição, e o corpo da
 * resposta não é nosso para garantir que não o repita.
 *
 * @param {?Error} error falha da consulta.
 * @return {Object} campos seguros para o log.
 */
function errorFields(error) {
  if (!error) return {};
  const response = error.response;
  const body = response ? response.data : undefined;
  return {
    mensagem: error.message,
    status: response ? response.status : undefined,
    brapi: body && typeof body.message === "string" ?
      body.message.slice(0, 200) : undefined,
  };
}

/**
 * Uma página do `/quote/list`, em ordem de nome (ver `fetchAllQuotePages`).
 * Cada página conta uma consulta no teto comum de consultas à Brapi
 * (`reserveBrapiRequest`) antes de ser pedida.
 *
 * @param {number} page página, contada a partir de 1.
 * @return {Promise<Object>} o corpo da resposta.
 * @throws {BrapiLimitError} quando o teto do dia acabou; a página não é
 * pedida.
 */
async function fetchQuotePage(page) {
  if (!await reserveBrapiRequest()) throw new BrapiLimitError();
  const response = await axios.get("https://brapi.dev/api/quote/list", {
    params: {
      sortBy: "name",
      sortOrder: "asc",
      limit: QUOTE_LIST_PAGE_LIMIT,
      page,
    },
    headers: {Authorization: `Bearer ${BRAPI_TOKEN.value()}`},
    // O `timeout` do axios só mede o socket parado; o `signal` fecha o prazo
    // total, também para a resposta que chega aos poucos.
    timeout: BRAPI_PAGE_TIMEOUT_MS,
    signal: AbortSignal.timeout(BRAPI_PAGE_TIMEOUT_MS),
  });
  return response.data;
}

/**
 * Lista inteira da Brapi, com aviso no log quando ela para antes da última
 * página ou fica menor que o `totalCount`.
 *
 * @return {Promise<Object>} a lista, no formato de `fetchAllQuotePages`.
 */
async function loadFromBrapi() {
  const list = await fetchAllQuotePages(fetchQuotePage);
  const total = list.stocks.length;
  if (!list.complete) {
    logger.warn("Lista de ativos incompleta", {
      motivo: list.reason,
      lidos: total,
      ...errorFields(list.error),
    });
  } else if (list.totalCount !== null && total < list.totalCount) {
    logger.warn("Lista de ativos menor que o totalCount", {
      lidos: total,
      totalCount: list.totalCount,
    });
  }
  logger.info("Lista de ativos lida da Brapi", {
    total,
    completa: list.complete,
  });
  return list;
}

const cache = createListCache({
  ttlMs: LIST_CACHE_TTL_MS,
  retryMs: LIST_RETRY_MS,
  now: () => Date.now(),
  load: loadFromBrapi,
});

/**
 * Lista de ativos da Brapi (`/quote/list`), com todas as páginas, para a
 * seleção de ativos e a tela de cotações do app. Só atende usuário logado e
 * ignora o payload. Não conta na cota diária do usuário, mas cada página
 * pedida à Brapi conta no teto diário de consultas comum às duas funções
 * (`fetchQuotePage`). A instância guarda a lista completa por
 * `LIST_CACHE_TTL_MS` e a falha ou a lista incompleta ou vazia por
 * `LIST_RETRY_MS` (`createListCache`), e a lista servida desse cache não
 * conta no teto.
 *
 * Responde `{stocks, complete, fetchedAt}`, cada ativo com `stock`, `name`,
 * `close`, `change` e `logo`. `fetchedAt` é o instante da leitura na Brapi,
 * em ms epoch, também quando a lista vem do cache da instância: o app o
 * mostra como o horário da cotação. `complete` é `false` quando a lista parou
 * antes da última página (`fetchAllQuotePages`); o app então não a guarda no
 * lugar da cópia salva. Quando o teto recusa uma página, na 1ª ou depois dela
 * (`toListResponse`), a resposta é `resource-exhausted`, com o mesmo
 * `details` da recusa por cota da `updateCandlesticks`
 * (`quotaRefusalDetails`). Sem lista nenhuma por outra falha da 1ª página, a
 * resposta é `internal`. O token da Brapi vai no cabeçalho e nunca para o
 * log.
 */
exports.listAssets = onCall(OPTIONS, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required");
  }
  try {
    return toListResponse(await cache.get());
  } catch (error) {
    if (error instanceof BrapiLimitError) {
      logger.warn("Teto diário de consultas à Brapi atingido na lista");
      throw new HttpsError(
          "resource-exhausted",
          "Daily Brapi request limit reached",
          quotaRefusalDetails(new Date()),
      );
    }
    logger.error("Erro ao ler a lista de ativos", errorFields(error));
    throw new HttpsError("internal", "Failed to list assets");
  }
});
