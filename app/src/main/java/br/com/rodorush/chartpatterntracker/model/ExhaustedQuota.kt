package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log

/**
 * Até quando a cota diária de chamadas do usuário à `updateCandlesticks` segue esgotada, no
 * relógio do aparelho, enquanto o processo do app vive.
 *
 * Esgotada a cota, toda chamada volta recusada até a meia-noite UTC, e cada recusa ainda custa
 * uma invocação da função e uma leitura da cota no Firestore: sem este registro, a varredura
 * chamaria a função a cada par até o fim. O prazo é o que a função manda na recusa, em duração
 * ([retryAfterOf]), contado aqui a partir da busca que a recebeu. Vale para todos os pares,
 * porque a cota é do usuário.
 */
internal class ExhaustedQuota {
    @Volatile
    private var until = 0L

    /**
     * Executa [call], a chamada à `updateCandlesticks`, a menos que a cota esteja esgotada:
     * nesse caso lança [DailyQuotaExceededException] sem executá-la. Quando [call] lança a
     * recusa por cota com prazo, a cota fica esgotada até [now] mais o prazo, e a exceção segue
     * para o chamador. A recusa sem prazo e as demais exceções passam sem deixar registro.
     *
     * @param now instante da busca no relógio do aparelho, em ms epoch.
     */
    suspend fun <T> guard(now: Long, call: suspend () -> T): T {
        val exhaustedUntil = until
        if (now < exhaustedUntil) {
            Log.d(TAG, "updateCandlesticks não chamada: cota diária esgotada por mais ${(exhaustedUntil - now) / 1000} s")
            throw DailyQuotaExceededException(retryAfterMs = null, cause = null)
        }
        try {
            return call()
        } catch (e: DailyQuotaExceededException) {
            e.retryAfterMs?.let { until = now + it }
            throw e
        }
    }

    private companion object {
        const val TAG = "ExhaustedQuota"
    }
}
