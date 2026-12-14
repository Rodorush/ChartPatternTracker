package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log

/**
 * Até quando a cota diária de chamadas à `updateCandlesticks` segue esgotada, e de qual usuário,
 * no relógio do aparelho, enquanto o processo do app vive.
 *
 * Esgotada a cota, toda chamada do usuário volta recusada até a meia-noite UTC, e cada recusa
 * ainda custa uma invocação da função e uma leitura da cota no Firestore: sem este registro, a
 * varredura chamaria a função a cada par até o fim. O prazo é o que a função manda na recusa, em
 * duração ([retryAfterOf]), contado aqui a partir da busca que a recebeu. Vale para todos os
 * pares, porque a cota é do usuário, e só para ele: quem entra com outra conta no mesmo processo
 * volta a chamar a função. A recusa pelo teto diário comum a todos chega igual e é lembrada do
 * mesmo jeito: o teto também vira à meia-noite UTC.
 */
internal class ExhaustedQuota {
    private data class Exhaustion(val user: String?, val until: Long)

    @Volatile
    private var exhaustion: Exhaustion? = null

    /**
     * Executa [call], a chamada à `updateCandlesticks`, a menos que a cota de [user] esteja
     * esgotada: nesse caso lança [DailyQuotaExceededException] sem executá-la. Quando [call]
     * lança a recusa por cota com prazo, a cota de [user] fica esgotada até [now] mais o prazo, e
     * a exceção segue para o chamador. A recusa sem prazo e as demais exceções passam sem deixar
     * registro.
     *
     * @param user uid do usuário logado, dono da cota; `null` sem login.
     * @param now instante da busca no relógio do aparelho, em ms epoch.
     */
    suspend fun <T> guard(user: String?, now: Long, call: suspend () -> T): T {
        val current = exhaustion
        if (current != null && current.user == user && now < current.until) {
            Log.d(TAG, "updateCandlesticks não chamada: cota diária esgotada por mais ${(current.until - now) / 1000} s")
            throw DailyQuotaExceededException(retryAfterMs = null, cause = null)
        }
        try {
            return call()
        } catch (e: DailyQuotaExceededException) {
            e.retryAfterMs?.let { exhaustion = Exhaustion(user, now + it) }
            throw e
        }
    }

    private companion object {
        const val TAG = "ExhaustedQuota"
    }
}
