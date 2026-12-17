package br.com.rodorush.chartpatterntracker.ui.screen.authentication

import android.util.Patterns
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.ui.component.SignInInputField
import br.com.rodorush.chartpatterntracker.ui.component.SocialSignInButton
import br.com.rodorush.chartpatterntracker.ui.component.authErrorMessage
import br.com.rodorush.chartpatterntracker.ui.component.rememberGoogleSignInLauncher
import br.com.rodorush.chartpatterntracker.util.LocalAuthProvider
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider

@Composable
fun LoginScreen(
    onNavigateToRegister: () -> Unit,
    onSignedIn: () -> Unit,
    onNavigateToVerifyEmail: () -> Unit = {},
    onNavigateToForgotPassword: () -> Unit = {}
) {
    val context = LocalContext.current
    val authProvider = LocalAuthProvider.current // Obtemos o AuthProvider do CompositionLocal

    // Em tela grande o app gira, e o giro recria a Activity: o e-mail fica no estado salvo dela. A
    // senha não vai para o estado salvo e volta vazia depois do giro.
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    // Os erros só aparecem depois do primeiro toque em ENTRAR, e daí em diante seguem cada tecla.
    var showErrors by rememberSaveable { mutableStateOf(false) }
    val fieldErrors = loginFieldErrors(email, password)

    // Fluxo de Google Sign-In encapsulado (ver rememberGoogleSignInLauncher); a navegação
    // pós-sucesso é o onSignedIn, de quem hospeda a tela. Mesma ação reaproveitada no RegisterScreen.
    val launchGoogleSignIn = rememberGoogleSignInLauncher(onSuccess = onSignedIn)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.padding(16.dp))

        // Logo
        Image(
            painter = painterResource(id = R.drawable.logo),
            contentDescription = stringResource(id = R.string.app_name),
            modifier = Modifier
                .size(120.dp)
        )

        Spacer(modifier = Modifier.padding(24.dp))

        // Título
        Text(
            text = stringResource(R.string.sign_in_your_account),
            style = MaterialTheme.typography.displayMedium,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.padding(24.dp))

        // Campo Email
        SignInInputField(
            label = stringResource(R.string.email),
            placeholder = stringResource(R.string.email_example),
            value = email,
            onValueChange = { email = it },
            errorText = fieldErrors.email?.takeIf { showErrors }?.let { stringResource(it) }
        )

        Spacer(modifier = Modifier.padding(8.dp))

        // Campo Password
        SignInInputField(
            label = stringResource(R.string.password),
            placeholder = "********",
            value = password,
            onValueChange = { password = it },
            isPassword = true,
            errorText = fieldErrors.password?.takeIf { showErrors }?.let { stringResource(it) }
        )

        TextButton(
            onClick = onNavigateToForgotPassword,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(text = stringResource(R.string.forgot_password_link))
        }

        Spacer(modifier = Modifier.padding(8.dp))

        Button(
            onClick = {
                if (!fieldErrors.isValid) {
                    showErrors = true
                } else {
                    authProvider.signInWithEmailAndPassword(email.trim(), password) { success, error ->
                        if (success) {
                            if (authProvider.isEmailVerified()) {
                                onSignedIn()
                            } else {
                                onNavigateToVerifyEmail()
                            }
                        } else {
                            val errorMessage = context.getString(
                                authErrorMessage(error, fallback = R.string.login_error)
                            )
                            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text(text = stringResource(R.string.sign_in))
        }

        Spacer(modifier = Modifier.padding(8.dp))

        Text(
            text = stringResource(R.string.or_sign_in_with),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.padding(8.dp))

        // Botões Sociais
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SocialSignInButton(
                iconId = R.drawable.google_g_logo,
                contentDescription = "Google",
                onClick = launchGoogleSignIn
            )
        }

        Spacer(modifier = Modifier.padding(16.dp))

        // Texto "Don't have an account?"
        Row {
            Text(
                text = stringResource(R.string.don_t_have_an_account),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.sign_up),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onNavigateToRegister() }
            )
        }
    }
}

/** Texto do erro de cada campo do login, ou `null` quando o campo está certo. */
internal data class LoginFieldErrors(
    @StringRes val email: Int?,
    @StringRes val password: Int?
) {
    val isValid: Boolean get() = email == null && password == null
}

/**
 * Confere os campos do login antes de chamar o Firebase, para o toque em ENTRAR com campo vazio
 * ou e-mail mal formado dizer o que falta em vez de não fazer nada. O e-mail é conferido sem os
 * espaços das pontas, que o teclado deixa depois de uma sugestão; quem chama o Firebase também
 * deve mandá-lo assim.
 *
 * @param isEmailFormat diz se o texto tem formato de e-mail; o teste de unidade passa o seu,
 * porque o [Patterns.EMAIL_ADDRESS] não roda fora do Android.
 */
internal fun loginFieldErrors(
    email: String,
    password: String,
    isEmailFormat: (String) -> Boolean = { Patterns.EMAIL_ADDRESS.matcher(it).matches() }
): LoginFieldErrors = LoginFieldErrors(
    email = when {
        email.isBlank() -> R.string.login_email_required
        !isEmailFormat(email.trim()) -> R.string.login_email_invalid
        else -> null
    },
    password = if (password.isBlank()) R.string.login_password_required else null
)

@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    AuthProviderWrapper(authProvider = MockAuthProvider()) {
        LoginScreen(onNavigateToRegister = {}, onSignedIn = {})
    }
}