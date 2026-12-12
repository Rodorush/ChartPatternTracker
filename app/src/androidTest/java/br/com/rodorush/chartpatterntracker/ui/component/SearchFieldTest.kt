package br.com.rodorush.chartpatterntracker.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [SearchField] diante do Enter: o texto digitado não ganha quebra de linha, que esvaziaria a
 * lista filtrada.
 */
@RunWith(AndroidJUnit4::class)
class SearchFieldTest {

    @get:Rule
    val rule = createComposeRule()

    private fun setCampo() {
        rule.setContent {
            var texto by remember { mutableStateOf("") }
            SearchField(
                value = texto,
                onValueChange = { texto = it },
                placeholder = "Buscar",
                modifier = Modifier.testTag(TAG)
            )
        }
    }

    @Test
    fun quebraDeLinhaDigitadaNaoEntraNoTexto() {
        setCampo()
        rule.onNodeWithTag(TAG).performTextInput("WEGE3\n")
        rule.onNodeWithTag(TAG).assertTextEquals("WEGE3")
    }

    @Test
    fun acaoDeBuscarNaoAlteraOTexto() {
        setCampo()
        rule.onNodeWithTag(TAG).performTextInput("WEGE3")
        rule.onNodeWithTag(TAG).performImeAction()
        rule.onNodeWithTag(TAG).assertTextEquals("WEGE3")
    }

    private companion object {
        const val TAG = "busca"
    }
}
