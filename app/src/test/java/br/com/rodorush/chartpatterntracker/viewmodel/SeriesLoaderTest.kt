package br.com.rodorush.chartpatterntracker.viewmodel

import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.chartpatterntracker.model.DailyQuotaExceededException
import br.com.rodorush.chartpatterntracker.model.IntervalNotInPlanException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SeriesLoaderTest {

    private val fresh = listOf(candle(2))
    private val saved = listOf(candle(1))

    private var cacheCalls = 0

    private fun candle(time: Long) = Candlestick(time, 10f, 11f, 9f, 10.5f, 100)

    private suspend fun load(
        fromRepository: suspend () -> List<Candlestick>,
        fromStaleCache: suspend () -> List<Candlestick>
    ) = loadSeries(
        ticker = "PETR4",
        timeframe = "1d",
        fromRepository = fromRepository,
        fromStaleCache = { cacheCalls++; fromStaleCache() }
    )

    private suspend fun load(fromRepository: suspend () -> List<Candlestick>, staleCache: List<Candlestick>) =
        load(fromRepository) { staleCache }

    @Test
    fun `serie do repositorio dispensa o Room vencido`() = runTest {
        val result = load({ fresh }, saved)

        assertEquals(fresh, result.candles)
        assertFalse(result.stale)
        assertEquals(0, cacheCalls)
    }

    @Test
    fun `falha do repositorio serve o Room vencido marcado como desatualizado`() = runTest {
        val result = load({ throw IOException("sem rede") }, saved)

        assertEquals(saved, result.candles)
        assertTrue(result.stale)
        assertEquals(1, cacheCalls)
    }

    @Test
    fun `falha do repositorio sem Room relanca a falha`() = runTest {
        val failure = IOException("sem rede")

        val e = runCatching { load({ throw failure }, emptyList()) }.exceptionOrNull()

        assertSame(failure, e)
        assertEquals(1, cacheCalls)
    }

    @Test
    fun `falha ao ler o Room vencido relanca a falha do repositorio`() = runTest {
        val failure = IOException("sem rede")

        val e = runCatching {
            load({ throw failure }) { throw IllegalStateException("disco") }
        }.exceptionOrNull()

        assertSame(failure, e)
    }

    @Test
    fun `repositorio vazio sem falha nao le o Room vencido`() = runTest {
        // A resposta vazia da função já é a da Brapi, e o Room não tem a série na janela.
        val result = load({ emptyList() }, saved)

        assertTrue(result.candles.isEmpty())
        assertFalse(result.stale)
        assertEquals(0, cacheCalls)
    }

    private val planRefusal =
        IntervalNotInPlanException("WEGE3", "1wk", RuntimeException("failed-precondition"))
    private val quotaRefusal =
        DailyQuotaExceededException(retryAfterMs = 60_000, cause = RuntimeException("resource-exhausted"))

    @Test
    fun `recusa do plano serve o Room vencido`() = runTest {
        val result = load({ throw planRefusal }, saved)

        assertEquals(saved, result.candles)
        assertTrue(result.stale)
        assertEquals(1, cacheCalls)
    }

    @Test
    fun `recusa do plano sem Room relanca a recusa`() = runTest {
        val e = runCatching { load({ throw planRefusal }, emptyList()) }.exceptionOrNull()

        assertSame(planRefusal, e)
    }

    @Test
    fun `recusa por cota serve o Room vencido`() = runTest {
        val result = load({ throw quotaRefusal }, saved)

        assertEquals(saved, result.candles)
        assertTrue(result.stale)
        assertEquals(1, cacheCalls)
    }

    @Test
    fun `recusa por cota sem Room relanca a recusa`() = runTest {
        val e = runCatching { load({ throw quotaRefusal }, emptyList()) }.exceptionOrNull()

        assertSame(quotaRefusal, e)
    }

    @Test
    fun `falha ao ler o Room na recusa relanca a recusa`() = runTest {
        val e = runCatching {
            load({ throw quotaRefusal }) { throw IllegalStateException("disco") }
        }.exceptionOrNull()

        assertSame(quotaRefusal, e)
    }

    @Test
    fun `cancelamento do repositorio propaga sem ler o Room`() = runTest {
        val cancellation = CancellationException("varredura cancelada")

        val e = runCatching { load({ throw cancellation }, saved) }.exceptionOrNull()

        assertSame(cancellation, e)
        assertEquals(0, cacheCalls)
    }

    @Test
    fun `cancelamento ao ler o Room vencido propaga no lugar da falha`() = runTest {
        val cancellation = CancellationException("varredura cancelada")

        val e = runCatching {
            load({ throw IOException("sem rede") }) { throw cancellation }
        }.exceptionOrNull()

        assertSame(cancellation, e)
    }
}
