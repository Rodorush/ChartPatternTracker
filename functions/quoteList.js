/**
 * Lista de ativos da `listAssets`: as páginas do `/quote/list` da Brapi
 * juntadas numa lista só, e o cache dela na instância. Fica separada da
 * função para ser testada sem o SDK do Firebase.
 */

const {BrapiLimitError} = require("./rateLimit");

/**
 * Itens por página, o teto da Brapi. Sem `limit` na chamada, a resposta não
 * traz `hasNextPage`.
 */
const QUOTE_LIST_PAGE_LIMIT = 2000;

/**
 * Corta o laço se a Brapi mandar `hasNextPage` sem fim: 20 mil ativos, perto
 * de 10 vezes a B3.
 */
const MAX_QUOTE_LIST_PAGES = 10;

/**
 * Por quanto tempo a instância serve a lista completa sem ir de novo à
 * Brapi. A tela de cotações do app mostra o preço da lista com o horário da
 * leitura (`fetchedAt`), e no plano gratuito do token a Brapi atualiza a
 * cotação a cada 30 min: um prazo menor gastaria o teto diário de consultas
 * (`BRAPI_DAILY_LIMIT`) sem trazer preço novo. Ao mudar o plano, acompanhar a
 * frequência dele, e o atraso que o app avisa (`QUOTE_DELAY_MINUTES`).
 */
const LIST_CACHE_TTL_MS = 30 * 60 * 1000;

/**
 * Por quanto tempo a instância repete a falha, a lista incompleta ou a vazia
 * sem ir de novo à Brapi. Com os dois prazos, e não com o número de
 * chamadas do app, as consultas da lista à Brapi ficam limitadas mesmo
 * quando ela falha: no máximo `MAX_QUOTE_LIST_PAGES` páginas por minuto por
 * instância. A recusa pelo teto diário também é guardada por este prazo, e a
 * instância consulta o contador do teto no máximo uma vez por minuto.
 */
const LIST_RETRY_MS = 60 * 1000;

/**
 * Ativo do item do `/quote/list`, só com os campos que o app usa, ou `null`
 * quando o item não tem ticker. O campo de outro tipo vira `null`.
 *
 * @param {*} item item de `stocks`, como a Brapi o manda.
 * @return {?{stock: string, name: ?string, close: ?number, change: ?number,
 *   logo: ?string}} o ativo.
 */
function toQuote(item) {
  if (item === null || typeof item !== "object") return null;
  const stock = item.stock;
  if (typeof stock !== "string" || stock.trim() === "") return null;
  const text = (value) => typeof value === "string" ? value : null;
  const number = (value) => typeof value === "number" && isFinite(value) ?
    value : null;
  return {
    stock,
    name: text(item.name),
    close: number(item.close),
    change: number(item.change),
    logo: text(item.logo),
  };
}

/**
 * Lista de ativos de todas as páginas do `/quote/list`, da 1 até a que vem
 * com `hasNextPage` diferente de `true`. Perde as entradas sem ticker e o
 * ticker repetido.
 *
 * Quem chama pede as páginas em ordem de nome. A ordem padrão da Brapi é por
 * volume, que muda durante o pregão: entre uma página e a seguinte, um ativo
 * troca de página e aparece em duas ou em nenhuma. Na ordem de nome, ativos
 * com a mesma razão social empatam, como o papel e o seu fracionário, e a
 * Brapi não garante a ordem entre eles: o repetido sai aqui, mas um empatado
 * na virada da página ainda pode faltar. Por isso a resposta traz o
 * `totalCount` da última página, para quem chama avisar a lista menor.
 *
 * O `fetchedAt` é o instante em que a 1ª página foi pedida, igual na lista
 * completa e na incompleta: o app o mostra como o horário da cotação.
 *
 * A lista para antes da última página, com `complete: false` e as páginas já
 * lidas, quando uma página depois da 1ª falha ou vem sem `stocks`, quando uma
 * página vem vazia com `hasNextPage` ou quando a lista passa de
 * `MAX_QUOTE_LIST_PAGES` páginas.
 *
 * @param {function(number): Promise<Object>} fetchPage busca o corpo da
 * página pedida, contada a partir de 1.
 * @param {function(): number} now relógio, em ms epoch.
 * @return {Promise<{stocks: Array<Object>, complete: boolean,
 *   totalCount: ?number, fetchedAt: number, reason: ?string,
 *   error: ?Error}>} os ativos, se a lista chegou à última página, o
 *   `totalCount` dela, o instante da leitura e, na lista incompleta, o motivo
 *   e a falha da página, quando houve.
 * @throws {Error} a falha da 1ª página, ou a 1ª página sem `stocks`.
 */
async function fetchAllQuotePages(fetchPage, now = Date.now) {
  const fetchedAt = now();
  const stocks = [];
  const seen = new Set();
  const incomplete = (reason, error = null) =>
    ({stocks, complete: false, totalCount: null, fetchedAt, reason, error});

  for (let page = 1; page <= MAX_QUOTE_LIST_PAGES; page++) {
    let response;
    try {
      response = await fetchPage(page);
      // Resposta sem `stocks` é corpo de erro ou contrato novo, não lista
      // vazia.
      if (!response || !Array.isArray(response.stocks)) {
        throw new Error(`Página ${page} do /quote/list sem stocks`);
      }
    } catch (error) {
      if (page === 1) throw error;
      return incomplete(`Falhou a página ${page} do /quote/list`, error);
    }
    for (const item of response.stocks) {
      const quote = toQuote(item);
      if (quote && !seen.has(quote.stock)) {
        seen.add(quote.stock);
        stocks.push(quote);
      }
    }
    if (response.hasNextPage !== true) {
      const total = response.totalCount;
      return {
        stocks,
        complete: true,
        totalCount: typeof total === "number" ? total : null,
        fetchedAt,
        reason: null,
        error: null,
      };
    }
    if (response.stocks.length === 0) {
      return incomplete(`Página ${page} do /quote/list vazia com hasNextPage`);
    }
  }
  return incomplete(
      `/quote/list com hasNextPage depois de ${MAX_QUOTE_LIST_PAGES} páginas`);
}

/**
 * Resposta da `listAssets` para a lista da busca. Quando a lista parou porque
 * o teto diário de consultas à Brapi recusou uma página depois da 1ª, a
 * recusa vale como a da 1ª página, e a lista parcial não vai ao app: para
 * ele, a lista incompleta é falha do servidor, e a recusa pelo teto é
 * esperada.
 *
 * @param {Object} list a lista, no formato de `fetchAllQuotePages`.
 * @return {{stocks: Array<Object>, complete: boolean, fetchedAt: number}} a
 *   resposta, com o instante da leitura na Brapi em ms epoch.
 * @throws {BrapiLimitError} a recusa da página, quando o teto parou a lista.
 */
function toListResponse(list) {
  if (!list.complete && list.error instanceof BrapiLimitError) {
    throw list.error;
  }
  return {
    stocks: list.stocks,
    complete: list.complete,
    fetchedAt: list.fetchedAt,
  };
}

/**
 * Cache da lista na instância da função. `get` devolve o último resultado da
 * busca enquanto ele vale: a lista completa e com algum ativo por `ttlMs`, e
 * a falha, a lista incompleta ou a vazia por `retryMs`. Passado o prazo, as
 * chamadas simultâneas dividem uma só busca. Com o prazo vencido, a falha
 * chega a quem chamou, em vez da lista antiga, que traria preços velhos.
 *
 * @param {Object} options opções.
 * @param {number} options.ttlMs validade da lista completa, em ms.
 * @param {number} options.retryMs validade da falha e da lista incompleta ou
 * vazia, em ms.
 * @param {function(): number} options.now relógio, em ms epoch. O prazo conta
 * do início da busca.
 * @param {function(): Promise<Object>} options.load busca a lista, no formato
 * de `fetchAllQuotePages`.
 * @return {{get: function(): Promise<Object>}} o cache.
 */
function createListCache({ttlMs, retryMs, now, load}) {
  let last = null;
  let inFlight = null;

  return {
    get() {
      if (last && now() - last.at < last.validFor) return last.result;
      if (inFlight) return inFlight;
      const startedAt = now();
      // O `then` adia o `load` para depois da atribuição de `inFlight`: um
      // `load` que falha na hora não deixa a busca presa como em curso.
      const pending = Promise.resolve().then(load);
      inFlight = pending;
      const settle = (validFor) => {
        if (inFlight === pending) inFlight = null;
        last = {result: pending, at: startedAt, validFor};
      };
      pending.then(
          (value) => settle(
              value && value.complete && value.stocks.length > 0 ?
                ttlMs : retryMs),
          () => settle(retryMs));
      return pending;
    },
  };
}

module.exports = {
  QUOTE_LIST_PAGE_LIMIT,
  MAX_QUOTE_LIST_PAGES,
  LIST_CACHE_TTL_MS,
  LIST_RETRY_MS,
  toQuote,
  fetchAllQuotePages,
  toListResponse,
  createListCache,
};
