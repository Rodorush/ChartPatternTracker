package br.com.rodorush.chartpatterntracker.navigation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Volta ao login a partir das telas de autenticação. A seta e o "Entrar" do cadastro devolvem o
 * login que o abriu, sem empilhar outro: com outro login na pilha, o Voltar do sistema traria o
 * cadastro de novo. E o toque duplo num voltar não desempilha também o login.
 */
@RunWith(AndroidJUnit4::class)
class AuthenticationNavHostBackTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var navController: NavHostController

    private fun abrirLogin() {
        rule.setContent {
            navController = rememberNavController()
            AuthenticationNavHost(
                onSignedIn = {},
                navController = navController,
                authProvider = MockAuthProvider()
            )
        }
    }

    private fun abrirCadastro() {
        abrirLogin()
        rule.onNodeWithText(context.getString(R.string.sign_up)).performClick()
        rule.runOnIdle { assertEquals(ROUTE_REGISTER, navController.currentDestination?.route) }
    }

    private fun assertLoginSozinhoNaPilha() {
        rule.runOnIdle {
            assertEquals(ROUTE_LOGIN, navController.currentDestination?.route)
            assertNull(navController.previousBackStackEntry)
        }
    }

    @Test
    fun setaDoCadastroVoltaAoLoginSemEmpilhar() {
        abrirCadastro()
        rule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        assertLoginSozinhoNaPilha()
    }

    @Test
    fun entrarDoCadastroVoltaAoLoginSemEmpilhar() {
        abrirCadastro()
        rule.onNodeWithText(context.getString(R.string.sign_in)).performClick()
        assertLoginSozinhoNaPilha()
    }

    /**
     * Com o relógio parado, a tela que sai continua composta e recebe o segundo toque, como no
     * toque duplo durante a animação de saída. Sem a guarda, ele desempilharia também o login.
     */
    @Test
    fun toqueDuploNoVoltarDaSenhaEsquecidaNaoEsvaziaAPilha() {
        abrirLogin()
        rule.onNodeWithText(context.getString(R.string.forgot_password_link)).performClick()
        rule.runOnIdle {
            assertEquals(ROUTE_FORGOT_PASSWORD, navController.currentDestination?.route)
        }
        rule.mainClock.autoAdvance = false
        val voltar = rule.onNodeWithText(context.getString(R.string.forgot_password_back_to_login))
        voltar.performClick()
        voltar.performClick()
        rule.mainClock.autoAdvance = true
        assertLoginSozinhoNaPilha()
    }
}
