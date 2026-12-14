package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Pares de ativo e tempo gráfico que o plano do token da Brapi já recusou enquanto o processo
 * do app vive.
 *
 * A `updateCandlesticks` devolve à cota diária do usuário a chamada recusada por plano, até um
 * teto de devoluções por dia, mas cada recusa ainda custa uma ida à função e à Brapi, e a mesma
 * recusa voltaria em toda varredura. A chave é o par, não só o tempo gráfico: a recusa depende
 * do ativo, e há ativos que o plano libera em todos os tempos enquanto recusa outros no mesmo
 * tempo.
 */
internal class RefusedPairs {
    private val pairs: MutableSet<Pair<String, String>> = ConcurrentHashMap.newKeySet()

    /**
     * Executa [call], a busca remota do par (a leitura do Firestore e a chamada à
     * `updateCandlesticks`), a menos que o par já tenha sido recusado: nesse caso lança
     * [IntervalNotInPlanException] sem executá-la. O par recusado não lê nem o Firestore: a
     * primeira recusa gravou no Room o que ele tinha, e ninguém atualiza a série, porque o token
     * da função é o mesmo para todos os usuários. Quando [call] lança
     * [IntervalNotInPlanException], o par fica lembrado e a exceção segue para o chamador. As
     * demais exceções passam sem deixar registro.
     */
    suspend fun <T> guard(ticker: String, timeframe: String, call: suspend () -> T): T {
        val pair = ticker to timeframe
        if (pair in pairs) {
            Log.d(TAG, "Busca remota de $ticker-$timeframe não feita: par já recusado pelo plano")
            throw IntervalNotInPlanException(ticker, timeframe, cause = null)
        }
        try {
            return call()
        } catch (e: IntervalNotInPlanException) {
            pairs += pair
            throw e
        }
    }

    private companion object {
        const val TAG = "RefusedPairs"
    }
}
