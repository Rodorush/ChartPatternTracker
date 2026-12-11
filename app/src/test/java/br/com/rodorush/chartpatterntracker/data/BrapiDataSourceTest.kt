package br.com.rodorush.chartpatterntracker.data

import br.com.rodorush.chartpatterntracker.api.BrapiResponse
import br.com.rodorush.chartpatterntracker.api.BrapiResult
import br.com.rodorush.chartpatterntracker.api.HistoricalData
import br.com.rodorush.chartpatterntracker.model.Candlestick
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrapiDataSourceTest {

    @Test
    fun `historicalDataPrice vazio e serie sem velas`() {
        // É como a Brapi responde para o ativo sem negócios no período (SMAC em 1d).
        val result = BrapiResponse(listOf(BrapiResult(emptyList()))).toCandles()

        assertTrue(result.isSuccess)
        assertEquals(emptyList<Candlestick>(), result.getOrNull())
    }

    @Test
    fun `resposta sem historicalDataPrice e falha`() {
        val result = BrapiResponse(listOf(BrapiResult(null))).toCandles()

        assertTrue(result.isFailure)
    }

    @Test
    fun `resposta sem results e falha`() {
        assertTrue(BrapiResponse(emptyList()).toCandles().isFailure)
        assertTrue(BrapiResponse(null).toCandles().isFailure)
    }

    @Test
    fun `open nulo no JSON da Brapi nao vira abertura zero`() {
        // Itens diários de 10BK11 em 11/12/2026: a Brapi manda o 1d e o 1wk de alguns ETFs de
        // renda fixa com open null em todos os itens. Pelo Gson, o null num Double não nulo
        // virava 0.0, e a série seguia com abertura zero para os detectores e o gráfico.
        val json = """
            {"results":[{"historicalDataPrice":[
              {"date":1796785200,"open":null,"high":54.1,"low":53.9,"close":54.0,"volume":300,"adjustedClose":54.0},
              {"date":1796871600,"open":53.95,"high":54.16,"low":53.94,"close":54.02,"volume":342,"adjustedClose":54.02}
            ]}]}
        """.trimIndent()

        val candles = Gson().fromJson(json, BrapiResponse::class.java).toCandles().getOrThrow()

        assertEquals(listOf(Candlestick(1_796_871_600_000, 53.95f, 54.16f, 53.94f, 54.02f, 342)), candles)
    }

    @Test
    fun `itens todos sem abertura dao serie sem velas`() {
        // É como a função responde para o mesmo par, com os itens descartados.
        val response = BrapiResponse(
            listOf(BrapiResult(List(3) { HistoricalData(1_796_871_600L + it * 86_400, null, 54.16, 53.94, 54.02, 342) }))
        )

        val result = response.toCandles()

        assertTrue(result.isSuccess)
        assertEquals(emptyList<Candlestick>(), result.getOrNull())
    }

    @Test
    fun `item sem data valida ou sem preco fica de fora e os demais seguem`() {
        val valid = HistoricalData(1_700_000_000, 10.0, 11.0, 9.0, 10.5, 100)
        val response = BrapiResponse(
            listOf(
                BrapiResult(
                    listOf(
                        valid.copy(date = null),
                        valid.copy(date = 0),
                        valid.copy(high = null),
                        valid.copy(low = null),
                        valid.copy(close = null),
                        valid,
                        valid.copy(date = 1_700_086_400, volume = null)
                    )
                )
            )
        )

        val candles = response.toCandles().getOrThrow()

        assertEquals(
            listOf(
                Candlestick(1_700_000_000_000, 10f, 11f, 9f, 10.5f, 100),
                Candlestick(1_700_086_400_000, 10f, 11f, 9f, 10.5f, null)
            ),
            candles
        )
    }

    @Test
    fun `velas saem com o horario em milissegundos`() {
        val response = BrapiResponse(
            listOf(BrapiResult(listOf(HistoricalData(1_700_000_000, 10.0, 11.0, 9.0, 10.5, 100))))
        )

        val candles = response.toCandles().getOrThrow()

        assertEquals(listOf(Candlestick(1_700_000_000_000, 10f, 11f, 9f, 10.5f, 100)), candles)
    }
}
