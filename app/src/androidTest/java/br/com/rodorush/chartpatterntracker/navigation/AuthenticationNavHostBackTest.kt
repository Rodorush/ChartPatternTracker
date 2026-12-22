package br.com.rodorush.chartpatterntracker.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
 * Ida e volta entre o login e as telas que ele abre. A seta e o "Entrar" do cadastro devolvem o
 * login que o abriu, sem empilhar outro: com outro login na pilha, o Voltar do sistema traria o
 * cadastro de novo. O toque duplo num voltar não desempilha também o login, e o toque duplo num
 * link do login abre uma tela só e não volta dela.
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

    /**
     * Dois acionamentos antes de qualquer quadro novo, como no toque duplo que chega inteiro antes
     * de a tela aberta cobrir o login.
     */
    private fun tocarDuasVezesNoLogin(@StringRes link: Int) {
        abrirLogin()
        rule.mainClock.autoAdvance = false
        val no = rule.onNodeWithText(context.getString(link))
        no.performSemanticsAction(SemanticsActions.OnClick)
        no.performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
    }

    private fun assertAbertaUmaVezSobreOLogin(rota: String) {
        rule.runOnIdle {
            assertEquals(rota, navController.currentDestination?.route)
            assertEquals(ROUTE_LOGIN, navController.previousBackStackEntry?.destination?.route)
        }
    }

    @Test
    fun toqueDuploNoCadastreSeAbreUmCadastroSo() {
        tocarDuasVezesNoLogin(R.string.sign_up)
        assertAbertaUmaVezSobreOLogin(ROUTE_REGISTER)
        // O "Entrar", que espera a tela terminar de entrar, responde: o segundo toque não a prende.
        rule.onNodeWithText(context.getString(R.string.sign_in)).performClick()
        assertLoginSozinhoNaPilha()
    }

    @Test
    fun toqueDuploNoEsqueciMinhaSenhaAbreUmaTelaSo() {
        tocarDuasVezesNoLogin(R.string.forgot_password_link)
        assertAbertaUmaVezSobreOLogin(ROUTE_FORGOT_PASSWORD)
        rule.onNodeWithText(context.getString(R.string.forgot_password_back_to_login)).performClick()
        assertLoginSozinhoNaPilha()
    }

    /** Alguns quadros compõem a tela aberta pelo [link], sem terminar a transição de entrada. */
    private fun abrirSemTerminarDeEntrar(@StringRes link: Int) {
        abrirLogin()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText(context.getString(link)).performSemanticsAction(SemanticsActions.OnClick)
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
    }

    /**
     * O "Entrar" do cadastro fica na mesma posição do "Cadastre-se" do login, e o segundo toque de
     * um toque duplo cai nele com o cadastro ainda entrando.
     */
    @Test
    fun entrarDoCadastroAindaEntrandoNaoVoltaAoLogin() {
        abrirSemTerminarDeEntrar(R.string.sign_up)
        // O login ainda está composto, com o ENTRAR dele, que é um botão. O do cadastro é um texto.
        rule.onNode(
            hasText(context.getString(R.string.sign_in)) and
                SemanticsMatcher.keyNotDefined(SemanticsProperties.Role)
        ).performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        assertAbertaUmaVezSobreOLogin(ROUTE_REGISTER)
    }

    /** A seta não coincide com nada do login: quem desiste logo ao abrir volta no primeiro toque. */
    @Test
    fun setaDoCadastroAindaEntrandoVoltaAoLogin() {
        abrirSemTerminarDeEntrar(R.string.sign_up)
        rule.onNodeWithContentDescription(context.getString(R.string.back))
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        assertLoginSozinhoNaPilha()
    }

    /** Com o zoom da tela, o voltar da senha esquecida coincide com o link do login que a abre. */
    @Test
    fun voltarDaSenhaEsquecidaAindaEntrandoNaoVoltaAoLogin() {
        abrirSemTerminarDeEntrar(R.string.forgot_password_link)
        rule.onNodeWithText(context.getString(R.string.forgot_password_back_to_login))
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        assertAbertaUmaVezSobreOLogin(ROUTE_FORGOT_PASSWORD)
    }
}
