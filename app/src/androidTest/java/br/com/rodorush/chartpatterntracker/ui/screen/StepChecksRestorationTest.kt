package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Marcações de um passo da varredura ([rememberStepChecks]) diante da recriação da Activity, que
 * o [StateRestorationTester] simula: a composição recomeça do estado salvo, e o ViewModel, com a
 * seleção gravada, continua o mesmo.
 */
@RunWith(AndroidJUnit4::class)
class StepChecksRestorationTest {

    @get:Rule
    val rule = createComposeRule()

    private val lista = listOf("PETR4", "VALE3", "WEGE3")

    /** Passo mínimo: uma caixa por item, com a tag do item. */
    @Composable
    private fun Passo(items: List<String>, saved: List<String>) {
        var checked by rememberStepChecks(saved)
        Column {
            items.forEach { item ->
                Checkbox(
                    checked = item in checked,
                    onCheckedChange = { on -> checked = if (on) checked + item else checked - item },
                    modifier = Modifier.testTag(item)
                )
            }
        }
    }

    @Test
    fun marcacaoNaoGravadaSobreviveARecriacao() {
        val tester = StateRestorationTester(rule)
        tester.setContent { Passo(lista, saved = listOf("PETR4")) }
        rule.onNodeWithTag("VALE3").performClick()

        tester.emulateSavedInstanceStateRestore()

        rule.onNodeWithTag("PETR4").assertIsOn()
        rule.onNodeWithTag("VALE3").assertIsOn()
        rule.onNodeWithTag("WEGE3").assertIsOff()
    }

    @Test
    fun listaQueRecomecaVaziaECarregaDepoisMantemAsMarcacoes() {
        var items by mutableStateOf(lista)
        val tester = StateRestorationTester(rule)
        tester.setContent { Passo(items, saved = listOf("PETR4")) }
        rule.onNodeWithTag("PETR4").performClick()
        rule.onNodeWithTag("WEGE3").performClick()

        // Como na tela recriada: a lista recomeça vazia e carrega em seguida.
        items = emptyList()
        tester.emulateSavedInstanceStateRestore()
        items = lista

        rule.onNodeWithTag("PETR4").assertIsOff()
        rule.onNodeWithTag("VALE3").assertIsOff()
        rule.onNodeWithTag("WEGE3").assertIsOn()
    }

    @Test
    fun selecaoGravadaNovaReiniciaAsMarcacoes() {
        var saved by mutableStateOf(listOf("PETR4"))
        rule.setContent { Passo(lista, saved) }
        rule.onNodeWithTag("VALE3").performClick()

        saved = listOf("WEGE3")

        rule.onNodeWithTag("PETR4").assertIsOff()
        rule.onNodeWithTag("VALE3").assertIsOff()
        rule.onNodeWithTag("WEGE3").assertIsOn()
    }
}
