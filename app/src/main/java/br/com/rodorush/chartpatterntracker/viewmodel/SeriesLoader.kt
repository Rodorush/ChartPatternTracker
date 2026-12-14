package br.com.rodorush.chartpatterntracker.viewmodel

import br.com.rodorush.chartpatterntracker.model.CallRefusedException
import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.customlogs.Log
import kotlinx.coroutines.CancellationException

private const val TAG = "SeriesLoader"

/**
 * Série de um par e a origem dela.
 *
 * @property stale `true` quando a série veio do Room sem valer mais, porque nenhuma fonte
 * respondeu: quem a mostra avisa que ela pode estar desatualizada.
 */
data class SeriesLoad(
    val candles: List<Candlestick>,
    val stale: Boolean
)

/**
 * Busca a série de um par nas fontes em ordem: o repositório (Room válido, Firestore e a
 * `updateCandlesticks`) e, quando ele falha, o Room vencido. O app não consulta a Brapi: só a
 * função a consulta.
 *
 * Se o repositório respondeu vazio sem falha, a resposta é a da Brapi pela função, e o Room não
 * tem a série. Na falha, inclusive na recusa da função, pelo plano do token da Brapi ou pela cota
 * diária do usuário ([CallRefusedException]), vale o Room vencido, que já tem o que a leitura do
 * Firestore trouxe. Sem série no Room, a falha passa adiante, para quem chama contar o par como
 * falha.
 *
 * @param ticker e [timeframe] identificam o par no log.
 * @param fromRepository série válida do repositório; com exceção passa adiante, e vazia sem
 * falha encerra a busca.
 * @param fromStaleCache série do Room sem conferir a validade.
 * @return série vazia, com `stale = false`, quando o repositório respondeu vazio sem falha.
 * @throws CallRefusedException quando a função recusa o par e o Room não tem a série.
 * @throws Exception a falha do repositório, quando o Room também não tem a série.
 */
internal suspend fun loadSeries(
    ticker: String,
    timeframe: String,
    fromRepository: suspend () -> List<Candlestick>,
    fromStaleCache: suspend () -> List<Candlestick>
): SeriesLoad {
    val candles = try {
        fromRepository()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // O repositório já registrou a falha: a recusa como breadcrumb, o erro com a exceção, que
        // chega ao Crashlytics. Aqui o log vai sem ela, para não contar o erro duas vezes.
        val saved = readStaleCache(ticker, timeframe, fromStaleCache)
        if (saved.isEmpty()) throw e
        val cause = if (e is CallRefusedException) "Função recusou" else "Repositório falhou para"
        Log.w(TAG, "$cause $ticker-$timeframe (${e.javaClass.simpleName}); série vencida do Room")
        return SeriesLoad(saved, stale = true)
    }
    return SeriesLoad(candles, stale = false)
}

/** Lê o Room vencido; a falha dele não pode esconder a do repositório, que é a relançada. */
private suspend fun readStaleCache(
    ticker: String,
    timeframe: String,
    fromStaleCache: suspend () -> List<Candlestick>
): List<Candlestick> = try {
    fromStaleCache()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w(TAG, "Falha ao ler o Room vencido de $ticker-$timeframe: ${e.message}")
    emptyList()
}
