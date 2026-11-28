package br.com.rodorush.chartpatterntracker.model

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/**
 * Datas de nov/dez de 2026: sexta 27/11 e terça 01/12 têm pregão; sábado 28/11 não. O fechamento
 * dos dados na Brapi conta a partir das 19:00 ([B3Calendar.lastSettlement]).
 */
class EmptyPairsTest {

    private val empty = EmptyPairs()
    private var calls = 0

    private fun brt(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, B3Calendar.ZONE).toInstant().toEpochMilli()

    private val saturday = brt(2026, 11, 28, 10, 0)

    /** Simula a `updateCandlesticks` respondendo sem velas, lida da Brapi em [at]. */
    private fun noCandles(at: Long): RemoteCandlesticks {
        calls++
        return RemoteCandlesticks(emptyList(), at)
    }

    private fun withCandles(at: Long): RemoteCandlesticks {
        calls++
        return RemoteCandlesticks(listOf(Candlestick(at, 10f, 11f, 9f, 10.5f, 100)), at)
    }

    private suspend fun fetch(now: Long, ticker: String = "SMAC", timeframe: String = "1d") =
        empty.guard(ticker, timeframe, now) { noCandles(now) }

    @Test
    fun `primeira resposta vazia chama a funcao e devolve serie vazia`() = runTest {
        val result = fetch(saturday)

        assertEquals(1, calls)
        assertTrue(result.candles.isEmpty())
        assertEquals(saturday, result.fetchedAt)
    }

    @Test
    fun `par vazio nao chama a funcao de novo antes do proximo fechamento`() = runTest {
        fetch(saturday)

        val sameDay = fetch(brt(2026, 11, 28, 15, 0))
        fetch(brt(2026, 11, 30, 18, 59))

        assertEquals(1, calls)
        assertTrue(sameDay.candles.isEmpty())
        assertEquals(saturday, sameDay.fetchedAt)
    }

    @Test
    fun `depois do fechamento o par volta a ser consultado`() = runTest {
        fetch(saturday)

        fetch(brt(2026, 11, 30, 19, 0))

        assertEquals(2, calls)
    }

    @Test
    fun `resposta vazia durante o pregao vale ate o fechamento do dia`() = runTest {
        fetch(brt(2026, 12, 1, 11, 0))

        fetch(brt(2026, 12, 1, 18, 0))
        assertEquals(1, calls)

        fetch(brt(2026, 12, 1, 19, 0))
        assertEquals(2, calls)
    }

    @Test
    fun `resposta depois do fechamento vale ate o fechamento do pregao seguinte`() = runTest {
        fetch(brt(2026, 11, 27, 20, 0))

        fetch(brt(2026, 11, 30, 18, 59))
        assertEquals(1, calls)

        fetch(brt(2026, 11, 30, 19, 0))
        assertEquals(2, calls)
    }

    @Test
    fun `resposta com velas nao fica lembrada`() = runTest {
        empty.guard("PETR4", "1d", saturday) { withCandles(saturday) }

        empty.guard("PETR4", "1d", saturday) { withCandles(saturday) }

        assertEquals(2, calls)
    }

    @Test
    fun `par que volta a ter velas apaga o registro`() = runTest {
        fetch(saturday)
        val monday = brt(2026, 11, 30, 19, 0)
        empty.guard("SMAC", "1d", monday) { withCandles(monday) }

        // Mesmo instante da resposta com velas: sem registro, a função é chamada de novo.
        fetch(monday)

        assertEquals(3, calls)
    }

    @Test
    fun `outro tempo grafico do mesmo ativo segue chamando a funcao`() = runTest {
        fetch(saturday)

        fetch(saturday, timeframe = "1wk")

        assertEquals(2, calls)
    }

    @Test
    fun `mesmo tempo grafico em outro ativo segue chamando a funcao`() = runTest {
        fetch(saturday)

        fetch(saturday, ticker = "BRAX")

        assertEquals(2, calls)
    }

    @Test
    fun `falha nao fica lembrada`() = runTest {
        val failure = IllegalStateException("internal")
        val e = runCatching {
            empty.guard("SMAC", "1d", saturday) { calls++; throw failure }
        }.exceptionOrNull()
        assertSame(failure, e)

        fetch(saturday)

        assertEquals(2, calls)
    }
}
