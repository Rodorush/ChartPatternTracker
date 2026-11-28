package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeframeItemTest {

    /** Valores do parâmetro `interval` documentados em https://brapi.dev/docs/acoes. */
    private val brapiIntervals = setOf(
        "1m", "2m", "5m", "15m", "30m", "60m", "90m", "1h", "1d", "5d", "1wk", "1mo", "3mo"
    )

    @Test
    fun todoTempoGraficoEUmIntervaloQueABrapiConhece() {
        val unknown = TimeframeItem.availableTimeframes.map { it.value }.filterNot { it in brapiIntervals }
        assertTrue("Intervalos que a Brapi recusa com 400: $unknown", unknown.isEmpty())
    }

    @Test
    fun listaDeTemposGraficosNaoRepeteValor() {
        val values = TimeframeItem.availableTimeframes.map { it.value }
        assertEquals(values.size, values.toSet().size)
    }

    @Test
    fun duracaoCresceAoLongoDaLista() {
        val durations = TimeframeItem.availableTimeframes.map { it.value to it.durationMillis }
        assertTrue("Duração não positiva: $durations", durations.all { it.second > 0 })
        val outOfOrder = durations.zipWithNext().filter { (a, b) -> b.second <= a.second }
        assertTrue("A lista vai do menor tempo ao maior: $outOfOrder", outOfOrder.isEmpty())
    }

    @Test
    fun duracaoDoIntradiarioBateComOValor() {
        val unitMillis = mapOf("m" to 60_000L, "h" to 3_600_000L)
        val intraday = TimeframeItem.availableTimeframes.mapNotNull { item ->
            Regex("(\\d+)([mh])").matchEntire(item.value)?.let { match ->
                val (amount, unit) = match.destructured
                Triple(item.value, amount.toLong() * unitMillis.getValue(unit), item.durationMillis)
            }
        }
        // Garante que o padrão do valor casou com os intradiários, e não com nenhum.
        assertTrue(intraday.map { it.first }.containsAll(listOf("1m", "1h")))
        intraday.forEach { (value, expected, actual) -> assertEquals(value, expected, actual) }
    }

    @Test
    fun duracaoDoDiarioSemanalEMensal() {
        val day = 24 * 3_600_000L
        assertEquals(day, TimeframeItem.fromValue("1d")?.durationMillis)
        assertEquals(7 * day, TimeframeItem.fromValue("1wk")?.durationMillis)
        assertEquals(30 * day, TimeframeItem.fromValue("1mo")?.durationMillis)
    }

    @Test
    fun fromValueAchaCadaItemPeloValor() {
        TimeframeItem.availableTimeframes.forEach { item ->
            assertSame(item, TimeframeItem.fromValue(item.value))
        }
    }

    @Test
    fun fromValueDevolveNullParaValorForaDaLista() {
        assertNull(TimeframeItem.fromValue("4h"))
        assertNull(TimeframeItem.fromValue("1D"))
        assertNull(TimeframeItem.fromValue(""))
    }
}
