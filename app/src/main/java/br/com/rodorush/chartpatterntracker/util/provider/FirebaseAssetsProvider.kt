package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.api.StockQuote
import br.com.rodorush.chartpatterntracker.model.AssetItem
import br.com.rodorush.chartpatterntracker.model.cancellationAsFailure
import br.com.rodorush.chartpatterntracker.model.isDailyQuotaExceeded
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.AssetsProvider
import br.com.rodorush.customlogs.Log
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.ktx.functions
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Objects

private const val TAG = "FirebaseAssetsProvider"

/**
 * Lista de ativos da função `listAssets`, que junta no servidor as páginas do `/quote/list` da
 * Brapi, e a última carga guardada em [cache] para quando a função não responde. Vive como
 * `single` no Koin (`di/AppModule.kt`).
 */
class FirebaseAssetsProvider internal constructor(
    private val cache: AssetListCache
) : AssetsProvider {

    override suspend fun fetchAssets(
        useLastLoad: Boolean,
        onResult: (assets: List<AssetItem>, fetchedAt: Long?) -> Unit
    ) {
        val list = loadQuoteList(
            fromServer = ::callListAssets,
            cache = cache,
            useLastLoad = useLastLoad
        )
        onResult(list.stocks.map { it.toAssetItem() }, list.fetchedAt)
    }

    /**
     * @throws IncompleteQuoteListException quando a função devolve a lista incompleta.
     * @throws QuoteListRefusedException quando a função recusa a lista pelo teto diário.
     * @throws IllegalStateException quando a resposta não traz a lista
     * ([parseListAssetsResponse]) ou quando a Task do Firebase é cancelada com a coroutine ativa.
     */
    private suspend fun callListAssets(): QuoteList {
        val result = try {
            Firebase.functions.getHttpsCallable("listAssets").call().await()
        } catch (e: CancellationException) {
            throw cancellationAsFailure(e)
        } catch (e: FirebaseFunctionsException) {
            if (isDailyQuotaExceeded(e.code.name, e.details)) throw QuoteListRefusedException(e)
            throw e
        }
        return parseListAssetsResponse(result.data)
    }
}

/**
 * Lista de ativos com o instante em que a `listAssets` a leu da Brapi.
 *
 * @property fetchedAt instante da leitura, em ms epoch. `null` quando não se sabe: na lista salva
 * no aparelho, que não guarda o horário, e na resposta de uma versão da função sem o campo.
 */
internal data class QuoteList(
    val stocks: List<StockQuote>,
    val fetchedAt: Long?
)

/**
 * Ativos da resposta da `listAssets`, `{stocks, complete, fetchedAt}`, com o instante da leitura
 * na Brapi. O item sem ticker fica de fora, e o campo de outro tipo vira `null`, ou o nome vazio.
 * O `fetchedAt` ausente, de outro tipo ou não positivo vira `null`.
 *
 * @throws IncompleteQuoteListException com os ativos e o instante da resposta, quando `complete`
 * não é `true`: a lista parou antes da última página do `/quote/list`.
 * @throws IllegalStateException quando a resposta não é um objeto com a lista `stocks`.
 */
internal fun parseListAssetsResponse(data: Any?): QuoteList {
    val response = data as? Map<*, *>
        ?: throw IllegalStateException("Resposta da listAssets sem objeto")
    val items = response["stocks"] as? List<*>
        ?: throw IllegalStateException("Resposta da listAssets sem lista de ativos")
    val stocks = items.mapNotNull { (it as? Map<*, *>)?.toStockQuote() }
    // O SDK entrega o número sem casas decimais como Integer, Long ou Double, conforme o tamanho.
    val fetchedAt = (response["fetchedAt"] as? Number)?.toLong()?.takeIf { it > 0 }
    if (response["complete"] != true) {
        throw IncompleteQuoteListException(
            stocks, "listAssets devolveu a lista incompleta", fetchedAt = fetchedAt
        )
    }
    return QuoteList(stocks, fetchedAt)
}

/** Ativo do item da resposta, ou `null` quando falta o ticker. */
private fun Map<*, *>.toStockQuote(): StockQuote? {
    val stock = (this["stock"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    return StockQuote(
        stock = stock,
        name = (this["name"] as? String).orEmpty(),
        close = (this["close"] as? Number)?.toDouble(),
        change = (this["change"] as? Number)?.toDouble(),
        logo = this["logo"] as? String
    )
}

/**
 * A lista parou antes da última página; [partial] traz os ativos já lidos, e [fetchedAt], o
 * instante da leitura na Brapi, quando a resposta o trouxe.
 */
internal class IncompleteQuoteListException(
    val partial: List<StockQuote>,
    message: String,
    cause: Exception? = null,
    val fetchedAt: Long? = null
) : Exception(message, cause)

/**
 * A `listAssets` recusou a lista porque o teto diário de consultas à Brapi, comum a ela e à
 * `updateCandlesticks`, acabou. É recusa esperada, como a da `updateCandlesticks` pelo mesmo teto.
 */
internal class QuoteListRefusedException(
    cause: Exception? = null
) : Exception("listAssets recusada pelo teto diário de consultas à Brapi", cause)

/**
 * Lista de ativos do servidor, com a última carga como reserva.
 *
 * A lista do servidor, quando chega com algum ativo, substitui a salva no [cache]. Se ela falha
 * ou chega vazia, a lista salva é devolvida quando [useLastLoad] permite. As duas fontes perdem
 * as entradas sem ticker ou com ticker em branco.
 *
 * Quando a lista vem incompleta ([IncompleteQuoteListException]), nada é gravado, para não
 * trocar a lista salva inteira por uma menor. A tela recebe a salva quando [useLastLoad] permite
 * e ela existe; senão, a incompleta.
 *
 * A falha do servidor chega ao Crashlytics, menos a recusa pelo teto diário
 * ([QuoteListRefusedException]), que é esperada e fica só no log.
 *
 * @param useLastLoad `false` para a tela de cotações, que mostra o preço com o horário da
 * leitura: sem o servidor, a lista volta vazia em vez de trazer os preços da última carga.
 * @return a lista, vazia quando nenhuma fonte tem ativos. Leva o `fetchedAt` da resposta quando é
 * a do servidor ou a parcial, e `null` quando é a salva, que não guarda o horário.
 */
internal suspend fun loadQuoteList(
    fromServer: suspend () -> QuoteList,
    cache: AssetListCache,
    useLastLoad: Boolean
): QuoteList {
    var failure: Exception? = null
    try {
        val response = fromServer()
        val stocks = response.stocks.withTicker()
        if (stocks.isNotEmpty()) {
            Log.d(TAG, "Carregados ${stocks.size} ativos da listAssets")
            saveQuietly(cache, stocks)
            return QuoteList(stocks, response.fetchedAt)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failure = e
    }

    val saved = if (useLastLoad) cache.load().withTicker() else emptyList()
    val incomplete = failure as? IncompleteQuoteListException
    val partial = incomplete?.partial.orEmpty().withTicker()
    when {
        // Sem a exceção: a recusa pelo teto é esperada e não vira evento no Crashlytics.
        failure is QuoteListRefusedException && saved.isNotEmpty() ->
            Log.w(TAG, "listAssets recusada pelo teto diário; servida a última carga (${saved.size} ativos)")
        failure is QuoteListRefusedException ->
            Log.w(TAG, "listAssets recusada pelo teto diário; sem lista para servir")
        // Com a exceção, a falha do servidor segue chegando ao Crashlytics: sem ela, a função
        // fora do ar ficaria escondida enquanto houvesse lista salva.
        saved.isNotEmpty() && failure is IncompleteQuoteListException ->
            Log.w(TAG, "Lista de ativos incompleta; servida a última carga (${saved.size} ativos)", failure)
        saved.isNotEmpty() && failure != null ->
            Log.w(TAG, "listAssets sem a lista de ativos; servida a última carga (${saved.size} ativos)", failure)
        saved.isNotEmpty() ->
            Log.w(TAG, "listAssets devolveu a lista de ativos vazia; servida a última carga (${saved.size} ativos)")
        partial.isNotEmpty() ->
            Log.w(TAG, "Lista de ativos incompleta; servida a lista parcial (${partial.size} ativos)", failure)
        failure != null -> Log.e(TAG, "Erro ao carregar lista de ativos", failure)
        else -> Log.w(TAG, "listAssets devolveu a lista de ativos vazia")
    }
    return if (saved.isNotEmpty()) QuoteList(saved, null) else QuoteList(partial, incomplete?.fetchedAt)
}

/** A lista nova vale para esta tela mesmo quando não pôde ser guardada para a próxima. */
private suspend fun saveQuietly(cache: AssetListCache, stocks: List<StockQuote>) {
    try {
        cache.save(stocks)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Lista de ativos não foi guardada para uso sem rede", e)
    }
}

/**
 * Descarta a entrada nula ou sem ticker. O Gson ignora a nulidade do Kotlin, e um `!= null` num
 * tipo não nulo pode ser removido pelo compilador; `Objects.nonNull` confere de fato.
 */
private fun List<StockQuote>.withTicker(): List<StockQuote> =
    filter { Objects.nonNull(it) && Objects.nonNull(it.stock) && it.stock.isNotBlank() }

private fun StockQuote.toAssetItem(): AssetItem {
    val norm = normalizeName(name)
    return AssetItem(
        ticker = stock,
        // A lista só traz `name`; os três campos levam o mesmo valor, e AssetItem.displayName
        // decide o que aparece, sem o valor igual ao ticker.
        shortName = norm,
        longName = norm,
        name = norm,
        lastPrice = close ?: 0.0,
        changePercent = change ?: 0.0,
        logo = logo ?: ""
    )
}

private fun normalizeName(s: String?): String {
    if (s.isNullOrBlank()) return ""
    return s.trim().replace("\\s+".toRegex(), " ")
}
