package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.rodorush.chartpatterntracker.model.Candlestick
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Enquadramento no JSON que o `updateChart` do `chart.html` recebe: vai junto das velas quando há
 * um guardado, e fica de fora quando não há, para a página abrir no enquadramento padrão.
 */
@RunWith(AndroidJUnit4::class)
class ChartPayloadViewportTest {

    private val velas = listOf(
        Candlestick(time = 1_700_000_000_000, open = 10f, high = 11f, low = 9f, close = 10.5f, volume = 100)
    )

    // O payload sai escapado para ir entre aspas simples no evaluateJavascript.
    private fun parse(payload: String) = JSONObject(payload.replace("\\\"", "\""))

    @Test
    fun enquadramentoGuardadoVaiNoPayload() {
        val json = parse(velas.toChartPayload(viewport = doubleArrayOf(4.5, 30.0)))

        val viewport = json.getJSONObject("viewport")
        assertEquals(4.5, viewport.getDouble("xStart"), 0.0)
        assertEquals(30.0, viewport.getDouble("xEnd"), 0.0)
        assertEquals(1, json.getJSONArray("candles").length())
    }

    @Test
    fun semEnquadramentoGuardadoOPayloadNaoTrazViewport() {
        val json = parse(velas.toChartPayload())

        assertFalse(json.has("viewport"))
    }
}
