package br.com.rodorush.chartpatterntracker.ui.screen

import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.rodorush.chartpatterntracker.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * Nomes curtos dos meses que o eixo de datas do gráfico recebe (`chart_short_months`). O
 * `chart.html` só os aceita com 12 itens; com outra contagem, o eixo volta ao inglês.
 */
@RunWith(AndroidJUnit4::class)
class ChartShortMonthsTest {

    private fun meses(idioma: String): List<String> {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val config = Configuration(app.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(idioma))
        }
        return app.createConfigurationContext(config).resources
            .getStringArray(R.array.chart_short_months).toList()
    }

    @Test
    fun cadaIdiomaTemDozeMeses() {
        listOf("pt-BR", "en-US", "es-ES").forEach { idioma ->
            assertEquals(idioma, 12, meses(idioma).size)
        }
    }

    @Test
    fun outubroSaiNoIdiomaDoApp() {
        assertEquals("out", meses("pt-BR")[9])
        assertEquals("Oct", meses("en-US")[9])
        assertEquals("oct", meses("es-ES")[9])
    }
}
