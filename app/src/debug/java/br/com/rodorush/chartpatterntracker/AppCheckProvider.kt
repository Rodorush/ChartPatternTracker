package br.com.rodorush.chartpatterntracker

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Provedor do App Check do build de debug.
 *
 * O arquivo existe só no source set `debug`, e a biblioteca `firebase-appcheck-debug` é
 * `debugImplementation`: nem a classe nem o registro dela vão no release, que tem o seu
 * `AppCheckProvider` em `app/src/release`.
 *
 * O segredo de debug não vem do build. Na primeira execução, o SDK o sorteia, guarda no
 * aparelho e o imprime no Logcat ("Enter this debug secret..."). Para o Firebase aceitar
 * o token, o segredo é cadastrado no Console, em App Check → Apps → Manage debug tokens.
 */
internal object AppCheckProvider {
    /** Nome do provedor, para o log de inicialização. */
    const val NOME = "Debug"

    fun factory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
}
