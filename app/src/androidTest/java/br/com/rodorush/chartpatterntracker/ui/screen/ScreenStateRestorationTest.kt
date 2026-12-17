package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.ui.screen.authentication.ForgotPasswordScreen
import br.com.rodorush.chartpatterntracker.ui.screen.authentication.LoginScreen
import br.com.rodorush.chartpatterntracker.ui.screen.authentication.RegisterScreen
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.AuthProvider
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * O que o usuário digitou ou abriu diante da recriação da Activity, que o giro em tela grande
 * provoca e o [StateRestorationTester] simula. Texto comum e diálogo aberto voltam; senha não vai
 * para o estado salvo e volta vazia.
 */
@RunWith(AndroidJUnit4::class)
class ScreenStateRestorationTest {

    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun campo(rotulo: String) = rule.onNodeWithText(rotulo)

    private fun campo(rotulo: Int) = campo(context.getString(rotulo))

    private fun SemanticsNodeInteraction.assertVazio() {
        val texto = fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertEquals("", texto)
    }

    @Test
    fun loginMantemOEmailEDescartaASenha() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            AuthProviderWrapper(authProvider = MockAuthProvider()) {
                LoginScreen(onNavigateToRegister = {}, onSignedIn = {})
            }
        }
        campo(R.string.email).performTextInput("giro@exemplo.com")
        campo(R.string.password).performTextInput("segredo1")

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.email).assert(hasText("giro@exemplo.com"))
        campo(R.string.password).assertVazio()
    }

    @Test
    fun cadastroMantemNomeEmailEAceiteEDescartaAsSenhas() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            AuthProviderWrapper(authProvider = MockAuthProvider()) {
                RegisterScreen(onSignedIn = {})
            }
        }
        campo(R.string.name).performTextInput("Giro Teste")
        campo(R.string.email).performTextInput("giro@exemplo.com")
        campo(R.string.password).performTextInput("segredo1")
        campo(R.string.confirm_the_password).performTextInput("segredo1")
        rule.onNode(isToggleable()).performClick()

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.name).assert(hasText("Giro Teste"))
        campo(R.string.email).assert(hasText("giro@exemplo.com"))
        campo(R.string.password).assertVazio()
        campo(R.string.confirm_the_password).assertVazio()
        rule.onNode(isToggleable()).assertIsOn()
    }

    @Test
    fun esqueciASenhaMantemOEmail() {
        val tester = StateRestorationTester(rule)
        tester.setContent {
            AuthProviderWrapper(authProvider = MockAuthProvider()) {
                ForgotPasswordScreen()
            }
        }
        campo(R.string.forgot_password_email_label).performTextInput("giro@exemplo.com")

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.forgot_password_email_label).assert(hasText("giro@exemplo.com"))
    }

    private fun perfil(
        tester: StateRestorationTester,
        authProvider: AuthProvider = MockAuthProvider(email = "giro@exemplo.com", displayName = "Giro")
    ) = tester.setContent {
        AuthProviderWrapper(authProvider = authProvider) {
            ProfileScreen(onNavigateBack = {})
        }
    }

    @Test
    fun perfilMantemODialogoDoNomeComOTextoDigitado() {
        val tester = StateRestorationTester(rule)
        perfil(tester)
        campo(R.string.change_name_title).performClick()
        campo(R.string.display_name).performTextReplacement("Giro Novo")

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.display_name).assert(hasText("Giro Novo"))
    }

    @Test
    fun perfilMantemODialogoDaSenhaComOsCamposVazios() {
        val tester = StateRestorationTester(rule)
        perfil(tester)
        campo(R.string.change_password_title).performClick()
        campo(R.string.new_password).performTextInput("segredo1")

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.new_password).assertVazio()
    }

    @Test
    fun perfilVoltaATrocaDaSenhaQuandoAReautenticacaoPerdeASenhaNova() {
        val tester = StateRestorationTester(rule)
        perfil(
            tester,
            TrocaDeSenhaPedeLoginRecente(MockAuthProvider(email = "giro@exemplo.com", displayName = "Giro"))
        )
        campo(R.string.change_password_title).performClick()
        campo(R.string.reauth_password_prompt).performTextInput("atual1")
        campo(R.string.new_password).performTextInput("segredo1")
        campo(R.string.confirm_new_password).performTextInput("segredo1")
        campo(R.string.save).performClick()
        campo(R.string.reauth_required).assertExists()

        tester.emulateSavedInstanceStateRestore()

        campo(R.string.reauth_required).assertDoesNotExist()
        campo(R.string.new_password).assertVazio()
        campo(R.string.confirm_new_password).assertVazio()
    }
}

/**
 * Pede login recente na troca de senha mesmo depois da reautenticação, que no [MockAuthProvider]
 * zera esse pedido. É o caminho que leva o Perfil à reautenticação da troca de senha.
 */
private class TrocaDeSenhaPedeLoginRecente(base: MockAuthProvider) : AuthProvider by base {
    override fun updatePassword(newPassword: String, onResult: (Boolean, String?) -> Unit) =
        onResult(false, AuthProvider.REQUIRES_RECENT_LOGIN)
}
