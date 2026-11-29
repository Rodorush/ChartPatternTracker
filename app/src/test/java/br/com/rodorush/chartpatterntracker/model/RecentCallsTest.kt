package br.com.rodorush.chartpatterntracker.model

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/**
 * Datas de nov/dez de 2026: segunda 30/11 e terça 01/12 têm pregão, das 10:00 às 19:00 para o
 * app ([B3Calendar.currentSessionStart]); sábado 28/11 não.
 */
class RecentCallsTest {

    private val recent = RecentCalls()
    private var calls = 0

    private fun brt(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, B3Calendar.ZONE).toInstant().toEpochMilli()

    private val minute = 60_000L

    /** Simula a `updateCandlesticks` respondendo com velas e o carimbo [fetchedAt] do servidor. */
    private fun withCandles(fetchedAt: Long): RemoteCandlesticks {
        calls++
        return RemoteCandlesticks(listOf(Candlestick(fetchedAt, 10f, 11f, 9f, 10.5f, 100)), fetchedAt)
    }

    private suspend fun fetch(now: Long, timeframe: String = "1d", serverAt: Long = now) =
        recent.guard("PETR4", timeframe, now) { withCandles(serverAt) }

    @Test
    fun `no pregao o par lido ha pouco nao chama a funcao`() = runTest {
        val first = brt(2026, 12, 1, 10, 30)
        fetch(first)

        val skipped = fetch(brt(2026, 12, 1, 10, 44))

        assertEquals(1, calls)
        assertTrue(skipped.candles.isEmpty())
        assertEquals(first, skipped.fetchedAt)
    }

    @Test
    fun `passado o intervalo o par volta a ser lido`() = runTest {
        fetch(brt(2026, 12, 1, 10, 30))
        fetch(brt(2026, 12, 1, 10, 45))
        assertEquals(2, calls)

        fetch(brt(2026, 12, 1, 11, 0), timeframe = "1h")
        fetch(brt(2026, 12, 1, 11, 59), timeframe = "1h")
        assertEquals(3, calls)
        fetch(brt(2026, 12, 1, 12, 0), timeframe = "1h")
        assertEquals(4, calls)
    }

    @Test
    fun `o intervalo conta no relogio do aparelho e nao no carimbo do servidor`() = runTest {
        val now = brt(2026, 12, 1, 10, 30)
        // Aparelho 20 min adiantado: o carimbo do servidor fica 20 min atrás do relógio dele.
        fetch(now, serverAt = now - 20 * minute)
        fetch(now + 5 * minute, serverAt = now - 15 * minute)
        assertEquals(1, calls)

        // Aparelho 1 h atrasado: o carimbo fica à frente, e o intervalo segue sendo de 15 min.
        fetch(now + 15 * minute, serverAt = now + 75 * minute)
        fetch(now + 29 * minute, serverAt = now + 89 * minute)
        fetch(now + 30 * minute, serverAt = now + 90 * minute)
        assertEquals(3, calls)
    }

    @Test
    fun `chamada do pregao anterior nao segura o par`() = runTest {
        fetch(brt(2026, 11, 30, 18, 55))
        fetch(brt(2026, 12, 1, 10, 0))

        assertEquals(2, calls)
    }

    @Test
    fun `chamada de antes da abertura nao segura o par`() = runTest {
        // 10 min cabem no intervalo do 1h, mas a chamada das 9:55 não é deste pregão.
        fetch(brt(2026, 12, 1, 9, 55), timeframe = "1h")
        fetch(brt(2026, 12, 1, 10, 5), timeframe = "1h")

        assertEquals(2, calls)
    }

    @Test
    fun `fora do pregao a funcao sempre e chamada`() = runTest {
        fetch(brt(2026, 11, 28, 10, 0))
        fetch(brt(2026, 11, 28, 10, 1))

        assertEquals(2, calls)
    }

    @Test
    fun `resposta vazia nao fica lembrada`() = runTest {
        val now = brt(2026, 12, 1, 10, 30)
        recent.guard("SMAC", "1d", now) { calls++; RemoteCandlesticks(emptyList(), now) }
        recent.guard("SMAC", "1d", now + minute) { calls++; RemoteCandlesticks(emptyList(), now) }

        assertEquals(2, calls)
    }

    @Test
    fun `excecao nao fica lembrada`() = runTest {
        val now = brt(2026, 12, 1, 10, 30)
        runCatching { recent.guard("PETR4", "1d", now) { calls++; error("falha") } }
        fetch(now + minute)

        assertEquals(2, calls)
    }

    @Test
    fun `cada par tem o seu registro`() = runTest {
        val now = brt(2026, 12, 1, 10, 30)
        fetch(now, timeframe = "1d")
        fetch(now + minute, timeframe = "1h")
        recent.guard("VALE3", "1d", now + minute) { withCandles(now) }

        assertEquals(3, calls)
    }
}
