package br.com.rodorush.chartpatterntracker.ui.screen

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.rodorush.chartpatterntracker.ui.component.PatternProviderWrapper
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockPatternProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * As mensagens de erro do detalhe do padrão saem do strings.xml, no idioma do app. Pelo app, a
 * tela só abre com o ID de um padrão da lista, e por isso o caminho de erro é provado aqui. A tela
 * é desenhada em en-US, qualquer que seja o idioma do aparelho: um texto fixo em português não
 * passaria.
 */
@RunWith(AndroidJUnit4::class)
class ChartPatternDetailErrorTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Composable
    private fun EmIngles(content: @Composable () -> Unit) {
        val config = Configuration(context.resources.configuration).apply { setLocale(Locale.US) }
        CompositionLocalProvider(
            LocalContext provides context.createConfigurationContext(config),
            LocalConfiguration provides config,
        ) {
            PatternProviderWrapper(patternProvider = MockPatternProvider(), content = content)
        }
    }

    @Test
    fun padraoInexistenteMostraNaoEncontrado() {
        rule.setContent {
            EmIngles { ChartPatternDetailScreen(patternId = "999") }
        }

        rule.onNodeWithText("Error loading: Pattern not found.").assertIsDisplayed()
    }

    @Test
    fun semIdMostraIdInvalido() {
        rule.setContent {
            EmIngles { ChartPatternDetailScreen(patternId = "") }
        }

        rule.onNodeWithText("Error loading: Invalid or missing ID.").assertIsDisplayed()
    }
}
