package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Hora da última chamada à `updateCandlesticks` que trouxe velas, por par de ativo e tempo
 * gráfico, no relógio do aparelho, enquanto o processo do app vive.
 *
 * Durante o pregão, o [CandleFreshness] segura a série lida há pouco pelo carimbo da função, que
 * é a hora do servidor. Com o relógio do aparelho adiantado além do intervalo de releitura, esse
 * carimbo já parece velho logo depois da leitura, e o par seria lido em toda busca, cada uma
 * descontando 1 da cota diária. Aqui o intervalo conta só no relógio do aparelho, então a
 * diferença entre os dois não entra. Depois que o app fecha, vale de novo só o carimbo.
 */
internal class RecentCalls {
    private val calledAt = ConcurrentHashMap<Pair<String, String>, Long>()

    /**
     * Executa [call], a chamada à `updateCandlesticks` para o par, a menos que este processo a
     * tenha feito há menos que o intervalo de releitura, no mesmo pregão
     * ([CandleFreshness.isWithinReread]). Nesse caso devolve a série vazia, sem executá-la, e
     * quem chama fica com as velas que o Room já tem. Só a resposta com velas fica lembrada;
     * a vazia é do [EmptyPairs], e as exceções passam sem deixar registro.
     *
     * @param now instante atual no relógio do aparelho, em ms epoch.
     */
    suspend fun guard(
        ticker: String,
        timeframe: String,
        now: Long,
        call: suspend () -> RemoteCandlesticks
    ): RemoteCandlesticks {
        val pair = ticker to timeframe
        val previous = calledAt[pair]
        if (previous != null && CandleFreshness.isWithinReread(previous, now, timeframe)) {
            Log.d(TAG, "updateCandlesticks($ticker,$timeframe) não chamada: par lido há pouco neste pregão")
            return RemoteCandlesticks(emptyList(), previous)
        }
        val result = call()
        if (result.candles.isNotEmpty()) calledAt[pair] = now
        return result
    }

    private companion object {
        const val TAG = "RecentCalls"
    }
}
