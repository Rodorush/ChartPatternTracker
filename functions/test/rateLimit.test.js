const {test} = require("node:test");
const assert = require("node:assert/strict");
const {
  DAILY_CALL_LIMIT,
  DAILY_REFUND_LIMIT,
  DAILY_QUOTA_REASON,
  utcDay,
  consumeQuota,
  refundQuota,
  quotaRefusalDetails,
} = require("../rateLimit");

const NOW = new Date("2026-11-15T13:45:00Z");
const NEXT_MIDNIGHT = new Date("2026-11-16T00:00:00Z");

test("o dia é contado em UTC", () => {
  assert.equal(utcDay(new Date("2026-11-15T23:59:59Z")), "2026-11-15");
  assert.equal(utcDay(new Date("2026-11-16T00:00:00Z")), "2026-11-16");
});

test("primeira chamada do dia começa a contagem", () => {
  assert.deepEqual(consumeQuota(undefined, NOW, 3), {
    allowed: true,
    next: {day: "2026-11-15", count: 1, expireAt: NEXT_MIDNIGHT},
  });
});

test("chamada no mesmo dia soma 1", () => {
  const result = consumeQuota({day: "2026-11-15", count: 1}, NOW, 3);
  assert.equal(result.allowed, true);
  assert.equal(result.next.count, 2);
});

test("a última chamada da cota passa e a seguinte é recusada", () => {
  const last = consumeQuota({day: "2026-11-15", count: 2}, NOW, 3);
  assert.equal(last.allowed, true);
  assert.equal(last.next.count, 3);
  assert.deepEqual(
      consumeQuota({day: "2026-11-15", count: 3}, NOW, 3),
      {allowed: false, next: null},
  );
});

test("o dia novo zera a contagem", () => {
  const result = consumeQuota({day: "2026-11-14", count: 3}, NOW, 3);
  assert.equal(result.allowed, true);
  assert.equal(result.next.day, "2026-11-15");
  assert.equal(result.next.count, 1);
});

test("documento malformado conta como zero", () => {
  const malformed = [
    null, "x", {}, {day: "2026-11-15"}, {day: "2026-11-15", count: "2"},
    {day: "2026-11-15", count: -1}, {day: "2026-11-15", count: 1.5},
  ];
  for (const state of malformed) {
    const result = consumeQuota(state, NOW, 3);
    assert.equal(result.allowed, true, JSON.stringify(state));
    assert.equal(result.next.count, 1, JSON.stringify(state));
  }
});

test("sem limite explícito, vale a cota padrão", () => {
  const atLimit = {day: "2026-11-15", count: DAILY_CALL_LIMIT};
  assert.equal(consumeQuota(atLimit, NOW).allowed, false);
  const belowLimit = {day: "2026-11-15", count: DAILY_CALL_LIMIT - 1};
  assert.equal(consumeQuota(belowLimit, NOW).allowed, true);
});

test("devolução no mesmo dia desconta 1 e soma uma devolução", () => {
  const reserved = consumeQuota({day: "2026-11-15", count: 4}, NOW, 10).next;
  assert.deepEqual(refundQuota(reserved, "2026-11-15"), {
    day: "2026-11-15",
    count: 4,
    refunded: 1,
    expireAt: NEXT_MIDNIGHT,
  });
});

test("a reserva seguinte mantém as devoluções do dia", () => {
  const state = {day: "2026-11-15", count: 4, refunded: 2};
  assert.deepEqual(consumeQuota(state, NOW, 10).next, {
    day: "2026-11-15",
    count: 5,
    refunded: 2,
    expireAt: NEXT_MIDNIGHT,
  });
});

test("o dia novo zera as devoluções", () => {
  const state = {day: "2026-11-14", count: 4, refunded: 2};
  assert.deepEqual(consumeQuota(state, NOW, 10).next, {
    day: "2026-11-15",
    count: 1,
    expireAt: NEXT_MIDNIGHT,
  });
});

test("a última devolução do teto passa e a seguinte não", () => {
  const last = refundQuota(
      {day: "2026-11-15", count: 5, refunded: 1}, "2026-11-15", 2);
  assert.equal(last.count, 4);
  assert.equal(last.refunded, 2);
  assert.equal(refundQuota(last, "2026-11-15", 2), null);
});

test("sem teto explícito, vale o teto padrão de devoluções", () => {
  const atLimit = {day: "2026-11-15", count: 5, refunded: DAILY_REFUND_LIMIT};
  assert.equal(refundQuota(atLimit, "2026-11-15"), null);
  const belowLimit = {...atLimit, refunded: DAILY_REFUND_LIMIT - 1};
  assert.equal(
      refundQuota(belowLimit, "2026-11-15").refunded, DAILY_REFUND_LIMIT);
});

test("contagem de devoluções malformada conta como zero", () => {
  for (const refunded of [undefined, null, "2", -1, 1.5]) {
    const state = {day: "2026-11-15", count: 3, refunded};
    assert.equal(
        refundQuota(state, "2026-11-15", 2).refunded, 1, String(refunded));
    assert.equal(consumeQuota(state, NOW, 10).next.refunded, undefined);
  }
});

test("devolução da única chamada do dia volta a contagem a zero", () => {
  const result = refundQuota({day: "2026-11-15", count: 1}, "2026-11-15");
  assert.equal(result.count, 0);
});

test("devolução não desconta a cota de outro dia", () => {
  assert.equal(refundQuota({day: "2026-11-16", count: 1}, "2026-11-15"), null);
  assert.equal(refundQuota({day: "2026-11-14", count: 5}, "2026-11-15"), null);
});

test("sem contagem a devolver, a devolução não muda nada", () => {
  const nothing = [
    undefined, null, "x", {}, {day: "2026-11-15"},
    {day: "2026-11-15", count: 0}, {day: "2026-11-15", count: "2"},
    {day: "2026-11-15", count: -1}, {day: "2026-11-15", count: 1.5},
  ];
  for (const state of nothing) {
    assert.equal(refundQuota(state, "2026-11-15"), null, JSON.stringify(state));
  }
});

test("a recusa por cota manda o motivo e o prazo até a meia-noite UTC", () => {
  assert.deepEqual(quotaRefusalDetails(NOW), {
    reason: DAILY_QUOTA_REASON,
    retryAfterMs: NEXT_MIDNIGHT.getTime() - NOW.getTime(),
  });
});

test("o prazo da recusa vai de 24 h na virada a 1 min antes dela", () => {
  const midnight = quotaRefusalDetails(new Date("2026-11-15T00:00:00Z"));
  assert.equal(midnight.retryAfterMs, 24 * 60 * 60 * 1000);
  const lastMinute = quotaRefusalDetails(new Date("2026-11-15T23:59:00Z"));
  assert.equal(lastMinute.retryAfterMs, 60 * 1000);
});

test("o motivo da recusa por cota é o que o app compara", () => {
  assert.equal(DAILY_QUOTA_REASON, "daily-quota");
});
