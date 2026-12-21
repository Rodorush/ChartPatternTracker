package br.com.rodorush.chartpatterntracker.navigation

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.util.AppPreferences
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Toque duplo no "Li e concordo" do primeiro uso e nos itens do menu: abre uma tela só. E o segundo
 * toque no aceite, que pode cair no Sair do menu que está entrando, não encerra a sessão.
 *
 * O aceite é gravado nas preferências do app instalado, então o teste usa uma conta própria e
 * devolve o conjunto de aceites que encontrou.
 */
@RunWith(AndroidJUnit4::class)
class AppNavHostDoubleTapTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = context.getSharedPreferences(AppPreferences.FILE_NAME, Context.MODE_PRIVATE)

    private lateinit var navController: NavHostController
    private lateinit var aceitesAntes: Set<String>
    private var saidas = 0

    @Before
    fun guardarAceites() {
        aceitesAntes = AppPreferences(prefs).disclaimerAcceptedUids
    }

    @After
    fun devolverAceites() {
        val editor = prefs.edit()
        if (aceitesAntes.isEmpty()) editor.remove(CHAVE_ACEITES)
        else editor.putStringSet(CHAVE_ACEITES, aceitesAntes)
        editor.commit()
    }

    private fun abrirAviso() {
        rule.setContent {
            navController = rememberNavController()
            AuthProviderWrapper(authProvider = MockAuthProvider(uid = CONTA_DE_TESTE)) {
                AppNavHost(navController = navController, onLogout = { saidas++ })
            }
        }
        rule.runOnIdle {
            assertEquals(Screen.Disclaimer.route, navController.currentDestination?.route)
        }
    }

    private fun acionar(texto: Int) {
        rule.onNodeWithText(context.getString(texto))
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun assertMenuSozinhoNaPilha() {
        rule.runOnIdle {
            assertEquals(Screen.Main.route, navController.currentDestination?.route)
            assertNull(navController.previousBackStackEntry)
        }
    }

    private fun assertSairFunciona() {
        rule.onNodeWithText(context.getString(R.string.logout)).performClick()
        rule.runOnIdle { assertEquals(1, saidas) }
    }

    @Test
    fun toqueDuploNoAceiteAbreUmMenuSo() {
        abrirAviso()
        // Com o relógio parado, os dois chegam antes de o menu cobrir o aviso.
        rule.mainClock.autoAdvance = false
        acionar(R.string.disclaimer_accept)
        acionar(R.string.disclaimer_accept)
        rule.mainClock.autoAdvance = true
        assertMenuSozinhoNaPilha()
        // O menu que ficou responde: o segundo toque não o deixa preso como ainda entrando.
        assertSairFunciona()
    }

    @Test
    fun sairSoValeComOMenuJaAberto() {
        abrirAviso()
        rule.mainClock.autoAdvance = false
        acionar(R.string.disclaimer_accept)
        // Alguns quadros compõem o menu, sem terminar a transição de entrada.
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        acionar(R.string.logout)
        assertEquals(0, saidas)

        rule.mainClock.autoAdvance = true
        assertMenuSozinhoNaPilha()
        assertSairFunciona()
    }

    /** Configurações representa os três itens do menu: os outros dois abrem telas que usam a rede. */
    @Test
    fun toqueDuploEmConfiguracoesAbreUmaTelaSo() {
        abrirAviso()
        acionar(R.string.disclaimer_accept)
        assertMenuSozinhoNaPilha()
        rule.mainClock.autoAdvance = false
        acionar(R.string.settings)
        acionar(R.string.settings)
        rule.mainClock.autoAdvance = true
        rule.runOnIdle {
            assertEquals(Screen.Settings.route, navController.currentDestination?.route)
            assertEquals(Screen.Main.route, navController.previousBackStackEntry?.destination?.route)
        }
    }

    private companion object {
        const val CONTA_DE_TESTE = "teste-toque-duplo"
        const val CHAVE_ACEITES = "disclaimer_accepted_uids"
    }
}
