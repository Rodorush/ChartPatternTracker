package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.rodorush.chartpatterntracker.model.Candlestick
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * JSON que o `updateChart` do `chart.html` recebe. Vai à página como literal de objeto, sem escape
 * próprio: o enquadramento entra só quando há um guardado, e o nome do padrão no rótulo do destaque
 * chega igual, com apóstrofo e barra invertida.
 */
@RunWith(AndroidJUnit4::class)
class ChartPayloadTest {

    private val velas = listOf(
        Candlestick(time = 1_700_000_000_000, open = 10f, high = 11f, low = 9f, close = 10.5f, volume = 100)
    )

    @Test
    fun enquadramentoGuardadoVaiNoPayload() {
        val json = JSONObject(velas.toChartPayload(viewport = doubleArrayOf(4.5, 30.0)))

        val viewport = json.getJSONObject("viewport")
        assertEquals(4.5, viewport.getDouble("xStart"), 0.0)
        assertEquals(30.0, viewport.getDouble("xEnd"), 0.0)
        assertEquals(1, json.getJSONArray("candles").length())
    }

    @Test
    fun semEnquadramentoGuardadoOPayloadNaoTrazViewport() {
        val json = JSONObject(velas.toChartPayload())

        assertFalse(json.has("viewport"))
    }

    @Test
    fun nomeComApostrofoEBarraInvertidaChegaIgualAoRotulo() {
        val nome = "Bebê' \\ Abandonado \"Alta\""
        val destaque = mapOf(
            "type" to "REGULAR",
            "from" to 1_700_000_000_000,
            "to" to 1_700_086_400_000,
            "label" to mapOf("text" to nome, "placement" to "right-right")
        )

        val script = chartUpdateScript(velas.toChartPayload(highlights = listOf(destaque)))

        // O argumento da chamada tem de ser o próprio objeto: entre aspas, o JSONObject o recusaria.
        assertTrue(script.startsWith("updateChart(") && script.endsWith(")"))
        val json = JSONObject(script.removePrefix("updateChart(").removeSuffix(")"))
        val rotulo = json.getJSONArray("highlights").getJSONObject(0).getJSONObject("label")
        assertEquals(nome, rotulo.getString("text"))
    }
}
