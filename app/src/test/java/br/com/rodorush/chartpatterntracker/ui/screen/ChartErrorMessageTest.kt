package br.com.rodorush.chartpatterntracker.ui.screen

import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.viewmodel.ChartError
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * O erro da busca do gráfico chega à tela como [ChartError] e sai como texto do strings.xml, nos
 * três locales, sem a mensagem da exceção.
 */
class ChartErrorMessageTest {

    @Test
    fun `cada erro sai no seu texto`() {
        assertEquals(R.string.chart_error_no_candles, chartErrorMessage(ChartError.NO_CANDLES))
        assertEquals(R.string.chart_error_not_in_plan, chartErrorMessage(ChartError.NOT_IN_PLAN))
        assertEquals(R.string.chart_error_fetch_failed, chartErrorMessage(ChartError.FETCH_FAILED))
    }

    @Test
    fun `dois erros nao dividem o mesmo texto`() {
        val texts = ChartError.entries.map(::chartErrorMessage)

        assertEquals(ChartError.entries.size, texts.toSet().size)
    }
}
