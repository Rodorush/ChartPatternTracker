package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * Pares de ativo e tempo gráfico para os quais a `updateCandlesticks` acabou de responder sem
 * velas, enquanto o processo do app vive.
 *
 * Para o ativo sem negócios no período, a Brapi responde 200 sem velas. A função também responde
 * sem velas quando descarta todos os itens por falta de preço, como o `open: null` do `1d` e do
 * `1wk` de alguns ETFs de renda fixa. Nada vai para o Room nem para o Firestore, e
 * [CandleFreshness] nunca dá a série como atualizada: sem este registro, cada busca do par
 * chamaria a função de novo, e cada chamada desconta 1 da cota diária do usuário.
 *
 * A resposta vazia vale até o próximo fechamento da B3 ([B3Calendar.lastSettlement]), o mesmo
 * prazo da série com velas lida depois do fechamento. Ao contrário da recusa do plano, ela não
 * vale para sempre: o ativo pode voltar a negociar em qualquer pregão. O prazo vale também para
 * os intradiários, porque a série vazia é de 3 meses sem negócio. O ativo que volta a negociar
 * no meio do pregão só aparece depois do fechamento.
 *
 * Só a lista vazia da função conta como resposta vazia ([parseUpdateCandlesticksResponse]): a
 * resposta com itens e nenhuma vela válida é falha e não fica registrada.
 */
internal class EmptyPairs {
    private val answeredAt = ConcurrentHashMap<Pair<String, String>, Long>()

    /**
     * Executa [call], a chamada à `updateCandlesticks` para o par, a menos que ela tenha
     * respondido sem velas depois do último fechamento: nesse caso devolve a série vazia, com o
     * carimbo daquela resposta, sem executá-la. A resposta vazia de [call] fica lembrada; a que
     * traz velas apaga o registro do par. Exceções passam sem deixar registro.
     *
     * @param now instante atual, em ms epoch.
     */
    suspend fun guard(
        ticker: String,
        timeframe: String,
        now: Long,
        call: suspend () -> RemoteCandlesticks
    ): RemoteCandlesticks {
        val pair = ticker to timeframe
        val lastSettlement = B3Calendar.lastSettlement(Instant.ofEpochMilli(now)).toEpochMilli()
        val previous = answeredAt[pair]
        if (previous != null && previous >= lastSettlement) {
            Log.d(TAG, "updateCandlesticks($ticker,$timeframe) não chamada: par sem velas até o próximo fechamento")
            return RemoteCandlesticks(emptyList(), previous)
        }
        val result = call()
        if (result.candles.isEmpty()) {
            answeredAt[pair] = result.fetchedAt
        } else {
            answeredAt.remove(pair)
        }
        return result
    }

    private companion object {
        const val TAG = "EmptyPairs"
    }
}
