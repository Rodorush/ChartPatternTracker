const {test} = require("node:test");
const assert = require("node:assert/strict");
const {
  MAX_QUOTE_LIST_PAGES,
  toQuote,
  fetchAllQuotePages,
  toListResponse,
  createListCache,
} = require("../quoteList");
const {BrapiLimitError} = require("../rateLimit");

const quote = (stock) => ({
  stock,
  name: `Nome ${stock}`,
  close: 10,
  change: 1.5,
  logo: `https://icons.brapi.dev/icons/${stock}.svg`,
});
const PETR = quote("PETR4");
const VALE = quote("VALE3");
const WEGE = quote("WEGE3");

const page = (stocks, extra = {}) => ({stocks, ...extra});

test("páginas são pedidas em ordem e juntadas até a última", async () => {
  const asked = [];
  const list = await fetchAllQuotePages(async (n) => {
    asked.push(n);
    return n === 1 ?
      page([PETR], {hasNextPage: true}) :
      page([VALE], {hasNextPage: false});
  });
  assert.deepEqual(asked, [1, 2]);
  assert.deepEqual(list.stocks, [PETR, VALE]);
  assert.equal(list.complete, true);
});

test("sem hasNextPage a lista para na primeira página", async () => {
  for (const hasNextPage of [undefined, null, false]) {
    const asked = [];
    const list = await fetchAllQuotePages(async (n) => {
      asked.push(n);
      return page([PETR], {hasNextPage});
    });
    assert.deepEqual(asked, [1], String(hasNextPage));
    assert.deepEqual(list.stocks, [PETR]);
    assert.equal(list.complete, true);
  }
});

test("página vazia com hasNextPage deixa a lista incompleta", async () => {
  const asked = [];
  const list = await fetchAllQuotePages(async (n) => {
    asked.push(n);
    return n === 1 ?
      page([PETR], {hasNextPage: true}) :
      page([], {hasNextPage: true});
  });
  assert.deepEqual(asked, [1, 2]);
  assert.deepEqual(list.stocks, [PETR]);
  assert.equal(list.complete, false);
  assert.match(list.reason, /vazia/);
});

test("hasNextPage sem fim para no teto de páginas", async () => {
  const asked = [];
  const list = await fetchAllQuotePages(async (n) => {
    asked.push(n);
    return page([quote(`T${n}`)], {hasNextPage: true});
  });
  assert.deepEqual(
      asked, Array.from({length: MAX_QUOTE_LIST_PAGES}, (_, i) => i + 1));
  assert.equal(list.stocks.length, MAX_QUOTE_LIST_PAGES);
  assert.equal(list.complete, false);
});

test("lista menor que o totalCount sai completa, com ele", async () => {
  // Empate de nome na virada da página: a Brapi repetiu VALE3 e deixou WEGE3
  // de fora.
  const list = await fetchAllQuotePages(async (n) => n === 1 ?
    page([PETR, VALE], {hasNextPage: true, totalCount: 3}) :
    page([VALE], {hasNextPage: false, totalCount: 3}));
  assert.deepEqual(list.stocks, [PETR, VALE]);
  assert.equal(list.complete, true);
  assert.equal(list.totalCount, 3);
});

test("sem totalCount numérico a lista sai com totalCount nulo", async () => {
  const list = await fetchAllQuotePages(async () =>
    page([PETR], {totalCount: "3"}));
  assert.equal(list.totalCount, null);
});

test("ticker repetido entre páginas sai", async () => {
  const list = await fetchAllQuotePages(async (n) => n === 1 ?
    page([PETR, VALE], {hasNextPage: true}) :
    page([VALE, WEGE]));
  assert.deepEqual(list.stocks, [PETR, VALE, WEGE]);
});

test("entrada nula, sem ticker ou com ticker em branco sai", async () => {
  const list = await fetchAllQuotePages(async () => page([
    {name: "Sem ticker"},
    null,
    "PETR4",
    {stock: " ", name: "Em branco"},
    {stock: 42},
    PETR,
  ]));
  assert.deepEqual(list.stocks.map((q) => q.stock), ["PETR4"]);
});

test("página sem stocks é falha da página", async () => {
  const semStocks = {error: true};
  await assert.rejects(fetchAllQuotePages(async () => semStocks), /sem stocks/);
  await assert.rejects(fetchAllQuotePages(async () => null), /sem stocks/);

  const list = await fetchAllQuotePages(async (n) => n === 1 ?
    page([PETR], {hasNextPage: true}) :
    semStocks);
  assert.deepEqual(list.stocks, [PETR]);
  assert.equal(list.complete, false);
});

test("falha da primeira página chega como veio", async () => {
  const failure = new Error("sem rede");
  await assert.rejects(
      fetchAllQuotePages(async () => {
        throw failure;
      }),
      (e) => e === failure);
});

test("falha depois da primeira página deixa a lista incompleta", async () => {
  const failure = new Error("sem rede");
  const list = await fetchAllQuotePages(async (n) => {
    if (n === 1) return page([PETR], {hasNextPage: true});
    throw failure;
  });
  assert.deepEqual(list.stocks, [PETR]);
  assert.equal(list.complete, false);
  assert.equal(list.error, failure);
});

test("a lista leva o instante em que a 1ª página foi pedida", async () => {
  let clock = 1000;
  const list = await fetchAllQuotePages(async (n) => {
    clock += 500;
    return n === 1 ?
      page([PETR], {hasNextPage: true}) :
      page([VALE], {hasNextPage: false});
  }, () => clock);
  assert.equal(list.complete, true);
  assert.equal(list.fetchedAt, 1000);
});

test("a lista incompleta também leva o instante da leitura", async () => {
  const list = await fetchAllQuotePages(async (n) => {
    if (n === 1) return page([PETR], {hasNextPage: true});
    throw new Error("sem rede");
  }, () => 2000);
  assert.equal(list.complete, false);
  assert.equal(list.fetchedAt, 2000);
});

test("sem relógio a lista usa o instante atual", async () => {
  const before = Date.now();
  const list = await fetchAllQuotePages(async () => page([PETR]));
  assert.ok(list.fetchedAt >= before && list.fetchedAt <= Date.now());
});

test("a lista completa vai ao app com stocks, complete e fetchedAt", () => {
  const list = {
    stocks: [PETR], complete: true, totalCount: 1, fetchedAt: 1000,
    reason: null, error: null,
  };
  assert.deepEqual(
      toListResponse(list), {stocks: [PETR], complete: true, fetchedAt: 1000});
});

test("a lista parada por outra falha vai ao app incompleta", () => {
  const list = {
    stocks: [PETR], complete: false, totalCount: null, fetchedAt: 1000,
    reason: "Falhou a página 2", error: new Error("sem rede"),
  };
  assert.deepEqual(
      toListResponse(list), {stocks: [PETR], complete: false, fetchedAt: 1000});
});

test("a lista parada pelo teto depois da 1ª página vira a recusa", async () => {
  const refusal = new BrapiLimitError();
  const list = await fetchAllQuotePages(async (n) => {
    if (n === 1) return page([PETR], {hasNextPage: true});
    throw refusal;
  });
  assert.throws(() => toListResponse(list), (e) => e === refusal);
});

test("o ativo leva só os campos do app, com null no tipo errado", () => {
  assert.deepEqual(
      toQuote({
        stock: "PETR4",
        name: "Petrobras",
        close: 37.5,
        change: -1.2,
        logo: "https://icons.brapi.dev/icons/PETR4.svg",
        volume: 1000,
        market_cap: 1e9,
        sector: "Energy",
        type: "stock",
      }),
      {
        stock: "PETR4",
        name: "Petrobras",
        close: 37.5,
        change: -1.2,
        logo: "https://icons.brapi.dev/icons/PETR4.svg",
      });
  assert.deepEqual(
      toQuote({stock: "XPTO3", name: 1, close: "37", change: null}),
      {stock: "XPTO3", name: null, close: null, change: null, logo: null});
});

/**
 * Cache com relógio manual e `load` que devolve as listas em ordem e conta as
 * buscas.
 *
 * @param {Array<*>} results o que cada busca devolve; um `Error` é lançado.
 * @return {Object} o cache, o relógio e o contador.
 */
function fakeCache(results) {
  const state = {clock: 0, loads: 0};
  state.cache = createListCache({
    ttlMs: 100,
    retryMs: 10,
    now: () => state.clock,
    load: async () => {
      const result = results[state.loads++];
      if (result instanceof Error) throw result;
      return result;
    },
  });
  return state;
}

const complete = (stocks) => ({stocks, complete: true});

test("dentro do prazo a lista guardada volta sem nova busca", async () => {
  const first = complete([PETR]);
  const state = fakeCache([first, complete([VALE])]);
  assert.equal(await state.cache.get(), first);
  state.clock = 99;
  assert.equal(await state.cache.get(), first);
  assert.equal(state.loads, 1);
});

test("passado o prazo a lista é buscada de novo", async () => {
  const second = complete([VALE]);
  const state = fakeCache([complete([PETR]), second]);
  await state.cache.get();
  state.clock = 100;
  assert.equal(await state.cache.get(), second);
  assert.equal(state.loads, 2);
});

test("chamadas simultâneas dividem uma só busca", async () => {
  const first = complete([PETR]);
  const state = fakeCache([first, complete([VALE])]);
  const [a, b] = await Promise.all([state.cache.get(), state.cache.get()]);
  assert.equal(a, first);
  assert.equal(b, first);
  assert.equal(state.loads, 1);
});

test("lista incompleta ou vazia vale só pelo prazo curto", async () => {
  const partial = {stocks: [PETR], complete: false};
  const empty = complete([]);
  const full = complete([PETR, VALE]);
  const state = fakeCache([partial, empty, full]);
  assert.equal(await state.cache.get(), partial);
  state.clock = 9;
  assert.equal(await state.cache.get(), partial);
  assert.equal(state.loads, 1);
  state.clock = 10;
  assert.equal(await state.cache.get(), empty);
  state.clock = 20;
  assert.equal(await state.cache.get(), full);
  state.clock = 119;
  assert.equal(await state.cache.get(), full);
  assert.equal(state.loads, 3);
});

test("falha se repete pelo prazo curto sem nova busca", async () => {
  const failure = new Error("Brapi fora do ar");
  const full = complete([PETR]);
  const state = fakeCache([failure, full]);
  await assert.rejects(state.cache.get(), (e) => e === failure);
  state.clock = 9;
  await assert.rejects(state.cache.get(), (e) => e === failure);
  assert.equal(state.loads, 1);
  state.clock = 10;
  assert.equal(await state.cache.get(), full);
  assert.equal(state.loads, 2);
});

test("busca sem resposta válida vale só pelo prazo curto", async () => {
  const state = fakeCache([null, complete([PETR])]);
  assert.equal(await state.cache.get(), null);
  state.clock = 9;
  assert.equal(await state.cache.get(), null);
  assert.equal(state.loads, 1);
  state.clock = 10;
  assert.deepEqual(await state.cache.get(), complete([PETR]));
  assert.equal(state.loads, 2);
});

test("com o prazo vencido a falha chega em vez da lista antiga", async () => {
  const failure = new Error("Brapi fora do ar");
  const state = fakeCache([complete([PETR]), failure]);
  await state.cache.get();
  state.clock = 100;
  await assert.rejects(state.cache.get(), (e) => e === failure);
});

test("load que falha na hora não prende a busca como em curso", async () => {
  let calls = 0;
  const full = complete([PETR]);
  let clock = 0;
  const cache = createListCache({
    ttlMs: 100,
    retryMs: 10,
    now: () => clock,
    load: () => {
      calls++;
      if (calls === 1) throw new Error("falha síncrona");
      return Promise.resolve(full);
    },
  });
  await assert.rejects(cache.get(), /falha síncrona/);
  clock = 10;
  assert.equal(await cache.get(), full);
});
