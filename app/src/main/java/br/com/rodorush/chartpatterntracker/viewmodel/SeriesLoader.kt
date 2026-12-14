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
 * `updateCandlesticks`), a Brapi direta e, por último, o Room vencido.
 *
 * A Brapi direta e o Room vencido só entram quando o repositório falhou. Se ele respondeu vazio
 * sem falha, a resposta é a da Brapi pela função, com o mesmo `range`: a Brapi direta repetiria
 * a consulta, e o Room não tem a série. A recusa da função, pelo plano do token da Brapi ou pela
 * cota diária do usuário ([CallRefusedException]), vai direto ao Room vencido, que já tem o que a
 * leitura do Firestore trouxe: a Brapi direta recusaria o mesmo intervalo, e na cota ela
 * contornaria o limite do usuário.
 *
 * @param ticker e [timeframe] identificam o par no log.
 * @param fromRepository série válida do repositório; com exceção passa adiante, e vazia sem
 * falha encerra a busca.
 * @param fromBrapi série da Brapi direta; vazia ou com falha passa para o Room vencido.
 * @param fromStaleCache série do Room sem conferir a validade.
 * @return série vazia, com `stale = false`, quando o repositório respondeu vazio sem falha, ou
 * quando ele falhou, a Brapi direta respondeu sem velas e sem falha e o Room não tem a série.
 * @throws CallRefusedException quando a função recusa o par e o Room não tem a série.
 * @throws Exception a falha da Brapi direta, quando o Room também não tem a série.
 */
internal suspend fun loadSeries(
    ticker: String,
    timeframe: String,
    fromRepository: suspend () -> List<Candlestick>,
    fromBrapi: suspend () -> Result<List<Candlestick>>,
    fromStaleCache: suspend () -> List<Candlestick>
): SeriesLoad {
    var repositoryFailed = false
    val cached = try {
        fromRepository()
    } catch (e: CancellationException) {
        throw e
    } catch (e: CallRefusedException) {
        // A recusa já virou breadcrumb no repositório; aqui não vai ao Crashlytics.
        val saved = readStaleCache(ticker, timeframe, fromStaleCache)
        if (saved.isEmpty()) throw e
        Log.w(TAG, "Função recusou $ticker-$timeframe (${e.javaClass.simpleName}); série vencida do Room")
        return SeriesLoad(saved, stale = true)
    } catch (e: Exception) {
        // O repositório já registrou o erro; a Brapi direta é a próxima tentativa.
        repositoryFailed = true
        emptyList()
    }
    if (cached.isNotEmpty()) return SeriesLoad(cached, stale = false)
    if (!repositoryFailed) return SeriesLoad(emptyList(), stale = false)

    val direct = fromBrapi()
    val directFailure = direct.exceptionOrNull()
    // A fonte direta captura Exception e devolve o cancelamento dentro do Result.
    if (directFailure is CancellationException) throw directFailure
    val directCandles = direct.getOrNull().orEmpty()
    if (directCandles.isNotEmpty()) return SeriesLoad(directCandles, stale = false)

    val stale = readStaleCache(ticker, timeframe, fromStaleCache)
    if (stale.isNotEmpty()) {
        val message = "Nenhuma fonte respondeu; série vencida do Room para $ticker-$timeframe"
        if (directFailure != null) {
            // Com a exceção, a falha da Brapi direta segue chegando ao Crashlytics: sem ela, um
            // token revogado ficaria escondido enquanto houvesse série no Room.
            Log.w(TAG, message, directFailure, "ticker" to ticker, "timeframe" to timeframe)
        } else {
            Log.w(TAG, message)
        }
        return SeriesLoad(stale, stale = true)
    }
    if (directFailure != null) throw directFailure
    return SeriesLoad(emptyList(), stale = false)
}

/** Lê o Room vencido; a falha dele não pode esconder a da Brapi direta, que é a relançada. */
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
