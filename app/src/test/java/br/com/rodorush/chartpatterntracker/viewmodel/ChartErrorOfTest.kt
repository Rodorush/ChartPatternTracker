package br.com.rodorush.chartpatterntracker.viewmodel

import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.chartpatterntracker.model.DailyQuotaExceededException
import br.com.rodorush.chartpatterntracker.model.IntervalNotInPlanException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/**
 * O erro que o gráfico mostra para cada desfecho da cadeia de fontes do [loadSeries]: o
 * [chartErrorOf] recebe o que o `fetchData` recebe dela.
 */
class ChartErrorOfTest {

    private val candles = listOf(Candlestick(1, 10f, 11f, 9f, 10.5f, 100))

    private suspend fun outcome(
        fromRepository: suspend () -> List<Candlestick>,
        fromBrapi: Result<List<Candlestick>> = Result.failure(IOException("sem rede")),
        fromStaleCache: List<Candlestick> = emptyList()
    ): Result<SeriesLoad> = try {
        Result.success(
            loadSeries(
                ticker = "PETR4",
                timeframe = "1d",
                fromRepository = fromRepository,
                fromBrapi = { fromBrapi },
                fromStaleCache = { fromStaleCache }
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    @Test
    fun `serie com velas nao tem erro`() = runTest {
        assertNull(chartErrorOf(outcome({ candles })))
    }

    @Test
    fun `serie vencida do Room nao tem erro`() = runTest {
        // O gráfico mostra a série com o aviso de dados desatualizados, não com o de erro.
        val stale = outcome({ throw IOException("sem rede") }, fromStaleCache = candles)

        assertNull(chartErrorOf(stale))
    }

    @Test
    fun `repositorio vazio sem falha e serie sem velas`() = runTest {
        assertEquals(ChartError.NO_CANDLES, chartErrorOf(outcome({ emptyList() })))
    }

    @Test
    fun `recusa do plano e tempo indisponivel`() = runTest {
        val refused = outcome({ throw IntervalNotInPlanException("WEGE3", "1h", null) })

        assertEquals(ChartError.NOT_IN_PLAN, chartErrorOf(refused))
    }

    @Test
    fun `recusa por cota e limite diario`() = runTest {
        val refused = outcome({ throw DailyQuotaExceededException(null, null) })

        assertEquals(ChartError.QUOTA_EXCEEDED, chartErrorOf(refused))
    }

    @Test
    fun `recusa com serie no Room nao tem erro`() = runTest {
        // A série sai com o aviso de dados desatualizados.
        val plan = outcome({ throw IntervalNotInPlanException("WEGE3", "1h", null) }, fromStaleCache = candles)
        val quota = outcome({ throw DailyQuotaExceededException(null, null) }, fromStaleCache = candles)

        assertNull(chartErrorOf(plan))
        assertNull(chartErrorOf(quota))
    }

    @Test
    fun `nenhuma fonte e Room vazio e falha de busca`() = runTest {
        assertEquals(
            ChartError.FETCH_FAILED,
            chartErrorOf(outcome({ throw IOException("Unable to resolve host") }))
        )
    }
}
