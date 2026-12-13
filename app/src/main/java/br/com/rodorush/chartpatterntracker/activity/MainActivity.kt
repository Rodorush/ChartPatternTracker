package br.com.rodorush.chartpatterntracker.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.navigation.compose.rememberNavController
import br.com.rodorush.chartpatterntracker.navigation.AppNavHost
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.ui.theme.ChartPatternTrackerTheme
import br.com.rodorush.chartpatterntracker.util.LocalPatternProvider
import br.com.rodorush.chartpatterntracker.util.provider.FirebaseAuthProvider
import br.com.rodorush.chartpatterntracker.util.provider.FirebasePatternProvider
import br.com.rodorush.customlogs.Log
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {

    // ViewModel: sobrevive à recriação da Activity (tema, fonte, idioma) durante o signOut do
    // Google, que é assíncrono, e a nova instância não começa outra saída.
    private val exitGate: SessionExitGate by viewModels()

    // Sessão encerrada pelo Firebase com o app aberto (conta excluída ou desativada, senha trocada
    // ou token revogado em outro aparelho): sem isso, o usuário ficaria no menu com as chamadas
    // recusadas. O Sair passa pelo portão antes do signOut do leaveToLogin, então não cai aqui.
    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        if (exitGate.onAuthStateChanged(isSignedIn = auth.currentUser != null)) {
            Log.i(TAG, "Sessão encerrada fora do app; voltando ao login")
            leaveToLogin()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Voltar na tela de entrada do AppNavHost (o menu, ou o aviso de risco de primeiro
                // uso, que volta a aparecer) leva o app para segundo plano, com a sessão e a tela
                // como estão, e o ícone traz a tarefa de volta. O padrão do sistema não basta: ele
                // só faz isso com a Activity do ícone, e a MainActivity, aberta por intent
                // explícito, seria fechada. O voltar entre as telas do AppNavHost não passa por
                // aqui, porque o NavHost registra o dele depois.
                // Durante a saída para o login, não faz nada: a tela de login abriria com o app
                // já em segundo plano.
                if (!exitGate.isExiting) moveTaskToBack(true)
            }
        })

        setContent {
            ChartPatternTrackerTheme {
                val navController = rememberNavController()

                // Em paisagem, o furo da câmera fica na lateral, e as telas com Scaffold desenham o
                // conteúdo até a borda. O recuo lateral do recorte vale aqui, para todas as telas, e
                // é consumido: o safeDrawingPadding das telas sem Scaffold não recua de novo.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                        )
                ) {
                    AuthProviderWrapper(authProvider = FirebaseAuthProvider()) {
                        CompositionLocalProvider(LocalPatternProvider provides FirebasePatternProvider()) {
                            AppNavHost(
                                navController = navController,
                                onLogout = { handleLogout() }
                            )
                        }
                    }
                }
            }
        }
    }

    // Só com a tela visível: ao voltar do segundo plano, o Firebase chama o listener na hora com
    // o estado atual, e a troca de tela não acontece com o app em segundo plano.
    override fun onStart() {
        super.onStart()
        FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
    }

    override fun onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(authStateListener)
        super.onStop()
    }

    private fun handleLogout() {
        if (exitGate.tryBeginExit()) leaveToLogin()
    }

    private fun leaveToLogin() {
        val auth = FirebaseAuth.getInstance()
        val googleSignInClient = GoogleSignIn.getClient(
            this,
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build()
        )

        // 1. Deslogar do Firebase (sem efeito se a sessão já acabou)
        auth.signOut()

        // 2. Deslogar do Google Sign-In (para forçar a escolha de uma conta ao logar novamente)
        // 3. Redirecionar para a tela de login. Pelo applicationContext, porque esta instância pode
        // ter sido recriada enquanto o signOut do Google corria; o CLEAR_TASK fecha a que estiver
        // aberta.
        val appContext = applicationContext
        googleSignInClient.signOut().addOnCompleteListener {
            val intent = Intent(appContext, AuthenticationActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            appContext.startActivity(intent)
            finish()
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}

/**
 * Garante uma só saída da [MainActivity] para o login, venha ela do Sair do usuário ou do fim da
 * sessão pelo Firebase.
 *
 * Os dois caminhos se cruzam: o Sair chama `signOut`, que dispara o `AuthStateListener`, e a
 * exclusão de conta encerra a sessão sozinha antes de avisar a tela. Sem o portão, a tela de login
 * abriria duas vezes. É um ViewModel para valer também entre recriações da Activity.
 */
internal class SessionExitGate : ViewModel() {

    /** Saída para o login em curso, pedida pelo usuário ou pelo fim da sessão. */
    var isExiting = false
        private set

    /**
     * Pedido de saída do usuário (Sair, Recusar o aviso de risco, conta excluída pelo Perfil).
     *
     * @return `true` se a saída começa agora; `false` se já estava em curso.
     */
    fun tryBeginExit(): Boolean {
        if (isExiting) return false
        isExiting = true
        return true
    }

    /**
     * Mudança de sessão informada pelo `AuthStateListener`.
     *
     * @return `true` se a sessão acabou sem uma saída em curso, caso em que a saída começa agora.
     */
    fun onAuthStateChanged(isSignedIn: Boolean): Boolean = !isSignedIn && tryBeginExit()
}
