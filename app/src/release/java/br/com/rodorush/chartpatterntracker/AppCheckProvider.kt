package br.com.rodorush.chartpatterntracker

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Provedor do App Check do build de release: Play Integrity.
 *
 * O build de debug tem o seu `AppCheckProvider` em `app/src/debug`, com o provedor de debug,
 * que não entra neste pacote.
 */
internal object AppCheckProvider {
    /** Nome do provedor, para o log de inicialização. */
    const val NOME = "Play Integrity"

    fun factory(): AppCheckProviderFactory = PlayIntegrityAppCheckProviderFactory.getInstance()
}
