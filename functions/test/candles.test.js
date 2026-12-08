const {test} = require("node:test");
const assert = require("node:assert/strict");
const {
  toCandlesticks,
  findWindowStart,
  findStaleDocs,
} = require("../candles");

const FETCHED_AT = Date.parse("2026-11-16T21:30:00Z");

// Últimas velas diárias de PETR4 na Brapi em 16/11/2026, 00:00 de Brasília.
const HISTORY = [
  {
    date: 1794538800, open: 44.89, high: 45.44, low: 44.62, close: 45.3,
    volume: 23431100, adjustedClose: 45.3,
  },
  {
    date: 1794798000, open: 45.1, high: 45.39, low: 43.65, close: 44.02,
    volume: 30506500, adjustedClose: 44.02,
  },
];

test("converte a data de segundos para milissegundos", () => {
  const candles = toCandlesticks(HISTORY, FETCHED_AT);
  assert.deepEqual(candles.map((c) => c.time), [1794538800000, 1794798000000]);
});

test("carimba toda vela com o instante da consulta", () => {
  const candles = toCandlesticks(HISTORY, FETCHED_AT);
  assert.deepEqual(candles.map((c) => c.fetchedAt), [FETCHED_AT, FETCHED_AT]);
});

test("leva só os campos que o app lê", () => {
  assert.deepEqual(toCandlesticks(HISTORY, FETCHED_AT)[1], {
    time: 1794798000000,
    open: 45.1,
    high: 45.39,
    low: 43.65,
    close: 44.02,
    volume: 30506500,
    fetchedAt: FETCHED_AT,
  });
});

test("histórico vazio devolve lista vazia", () => {
  assert.deepEqual(toCandlesticks([], FETCHED_AT), []);
});

// Velas 1h de PETR4 em Brasília: na sexta 27/11/2026, depois do fechamento, a
// Brapi devolvia a vela das 17:00; na segunda, ela já não vem.
const FRI_16H = Date.parse("2026-11-27T16:00:00-03:00");
const FRI_17H = Date.parse("2026-11-27T17:00:00-03:00");
const MON_10H = Date.parse("2026-11-30T10:00:00-03:00");
const MON_11H = Date.parse("2026-11-30T11:00:00-03:00");
const FRI_READ = Date.parse("2026-11-27T18:30:00-03:00");
const MON_READ = Date.parse("2026-11-30T11:00:59-03:00");

test("apaga a vela que a resposta não trouxe de novo", () => {
  const existing = [
    {ref: "16h", time: FRI_16H, fetchedAt: FRI_READ},
    {ref: "17h", time: FRI_17H, fetchedAt: FRI_READ},
  ];
  const response = [{time: FRI_16H}, {time: MON_10H}];
  assert.deepEqual(findStaleDocs(existing, response, MON_READ), [
    {ref: "17h", time: FRI_17H, fetchedAt: FRI_READ},
  ]);
});

test("mantém as velas que voltaram na resposta", () => {
  const existing = [
    {ref: "16h", time: FRI_16H, fetchedAt: FRI_READ},
    {ref: "17h", time: FRI_17H, fetchedAt: FRI_READ},
  ];
  const response = [{time: FRI_16H}, {time: FRI_17H}];
  assert.deepEqual(findStaleDocs(existing, response, MON_READ), []);
});

test("mantém a vela gravada por uma chamada mais nova", () => {
  // Outra chamada leu a Brapi depois desta, já com a vela das 11:00, e
  // gravou antes.
  const existing = [
    {ref: "10h", time: MON_10H, fetchedAt: MON_READ + 2000},
    {ref: "11h", time: MON_11H, fetchedAt: MON_READ + 2000},
  ];
  const response = [{time: MON_10H}];
  assert.deepEqual(findStaleDocs(existing, response, MON_READ), []);
});

test("apaga o documento sem carimbo que a resposta não trouxe", () => {
  const existing = [{ref: "17h", time: FRI_17H}];
  assert.deepEqual(findStaleDocs(existing, [{time: MON_10H}], MON_READ), [
    {ref: "17h", time: FRI_17H},
  ]);
});

test("sem documentos gravados não há o que apagar", () => {
  assert.deepEqual(findStaleDocs([], [{time: FRI_16H}], MON_READ), []);
});

test("a janela começa na primeira vela da resposta", () => {
  const response = [{time: FRI_16H}, {time: MON_10H}];
  assert.equal(findWindowStart(response), FRI_16H);
});

test("vela sem data válida não alarga a janela", () => {
  const response = [{time: 0}, {time: NaN}, {time: MON_10H}, {time: FRI_16H}];
  assert.equal(findWindowStart(response), FRI_16H);
});

test("sem vela com data válida não há janela", () => {
  assert.equal(findWindowStart([]), null);
  assert.equal(findWindowStart([{time: 0}, {time: NaN}]), null);
});
