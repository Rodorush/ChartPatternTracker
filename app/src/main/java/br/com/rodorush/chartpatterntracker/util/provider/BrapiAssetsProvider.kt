package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.BuildConfig
import br.com.rodorush.chartpatterntracker.api.BrapiApiService
import br.com.rodorush.chartpatterntracker.api.BrapiApiService.QuoteListResponse
import br.com.rodorush.chartpatterntracker.api.BrapiApiService.StockQuote
import br.com.rodorush.chartpatterntracker.model.AssetItem
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.AssetsProvider
import br.com.rodorush.customlogs.Log
import kotlinx.coroutines.CancellationException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Objects

private const val TAG = "BrapiAssetsProvider"

/** Itens por página, o teto da Brapi. Sem `limit` na chamada, a resposta não traz `hasNextPage`. */
private const val QUOTE_LIST_PAGE_LIMIT = 2000

/** Corta o laço se a Brapi mandar `hasNextPage` sem fim: 20 mil ativos, perto de 10 vezes a B3. */
internal const val MAX_QUOTE_LIST_PAGES = 10

/**
 * Lista de ativos do `/quote/list` da Brapi, com todas as páginas, e a última carga guardada em
 * [cache] para quando a Brapi não responde. Vive como `single` no Koin (`di/AppModule.kt`).
 */
class BrapiAssetsProvider internal constructor(
    private val cache: AssetListCache
) : AssetsProvider {
    private val token = BuildConfig.BRAPI_TOKEN
    private val retrofit = Retrofit.Builder()
        .baseUrl("https://brapi.dev/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    private val service = retrofit.create(BrapiApiService::class.java)

    override suspend fun fetchAssets(useLastLoad: Boolean, onResult: (List<AssetItem>) -> Unit) {
        val stocks = loadQuoteList(
            fromBrapi = {
                fetchAllQuotePages { page ->
                    service.getQuoteList(
                        authorization = "Bearer $token",
                        // A ordem padrão é por volume, que embaralha as páginas: ver fetchAllQuotePages.
                        sortBy = "name",
                        sortOrder = "asc",
                        limit = QUOTE_LIST_PAGE_LIMIT,
                        page = page
                    )
                }
            },
            cache = cache,
            useLastLoad = useLastLoad
        )
        onResult(stocks.map { it.toAssetItem() })
    }
}

/**
 * Lista de ativos de todas as páginas do `/quote/list`, da 1 até a que vem com `hasNextPage`
 * diferente de `true`. Perde as entradas sem ticker e o ticker repetido.
 *
 * Quem chama pede as páginas em ordem de nome. A ordem padrão da Brapi é por volume, que muda
 * durante o pregão: entre uma página e a seguinte, um ativo troca de página e aparece em duas ou
 * em nenhuma. Na ordem de nome, ativos com a mesma razão social empatam, como o papel e o seu
 * fracionário, e a Brapi não garante a ordem entre eles: o repetido sai aqui, mas um empatado na
 * virada da página ainda pode faltar. A lista menor que o `totalCount` da última página segue
 * para a tela e para a cópia salva, com um aviso que chega ao Crashlytics.
 *
 * @param fetchPage busca a página pedida, contada a partir de 1.
 * @throws IncompleteQuoteListException com as páginas já lidas, quando uma página depois da 1ª
 * falha ou vem sem `stocks`, quando uma página vem vazia com `hasNextPage` ou quando a lista passa
 * de [MAX_QUOTE_LIST_PAGES] páginas. A falha da 1ª página sai como exceção comum.
 */
internal suspend fun fetchAllQuotePages(
    fetchPage: suspend (page: Int) -> QuoteListResponse
): List<StockQuote> {
    val stocks = mutableListOf<StockQuote>()
    fun incomplete(message: String, cause: Exception? = null) =
        IncompleteQuoteListException(stocks.distinctBy { it.stock }, message, cause)

    for (page in 1..MAX_QUOTE_LIST_PAGES) {
        val response = try {
            // Resposta sem `stocks` é corpo de erro ou contrato novo, não lista vazia.
            fetchPage(page).also { checkNotNull(it.stocks) { "Página $page do /quote/list sem stocks" } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (page == 1) throw e
            throw incomplete("Falhou a página $page do /quote/list", e)
        }
        val items = response.stocks.orEmpty()
        stocks += items.withTicker()
        if (response.hasNextPage != true) return stocks.distinctBy { it.stock }.also {
            val total = response.totalCount
            if (total != null && it.size < total) {
                val shortfall = IllegalStateException("/quote/list com ${it.size} de $total ativos")
                Log.w(TAG, "Lista de ativos menor que o totalCount", shortfall)
            }
        }
        if (items.isEmpty()) throw incomplete("Página $page do /quote/list vazia com hasNextPage")
    }
    throw incomplete("/quote/list com hasNextPage depois de $MAX_QUOTE_LIST_PAGES páginas")
}

/** A lista parou antes da última página; [partial] traz as já lidas, sem ticker repetido. */
internal class IncompleteQuoteListException(
    val partial: List<StockQuote>,
    message: String,
    cause: Exception? = null
) : Exception(message, cause)

/**
 * Lista de ativos da Brapi, com a última carga como reserva.
 *
 * A lista da Brapi, quando chega com algum ativo, substitui a salva no [cache]. Se ela falha ou
 * chega vazia, a lista salva é devolvida quando [useLastLoad] permite. As duas fontes perdem as
 * entradas sem ticker ou com ticker em branco.
 *
 * Quando falta uma página ([IncompleteQuoteListException]), nada é gravado, para não trocar a
 * lista salva inteira por uma menor. A tela recebe a salva quando [useLastLoad] permite e ela
 * existe; senão, as páginas lidas.
 *
 * @param useLastLoad `false` para a tela que mostra o preço como atual: sem a Brapi, a lista
 * volta vazia em vez de trazer os preços da última carga.
 * @return lista vazia quando nenhuma fonte tem ativos.
 */
internal suspend fun loadQuoteList(
    fromBrapi: suspend () -> List<StockQuote>,
    cache: AssetListCache,
    useLastLoad: Boolean
): List<StockQuote> {
    var failure: Exception? = null
    try {
        val stocks = fromBrapi().withTicker()
        if (stocks.isNotEmpty()) {
            Log.d(TAG, "Carregados ${stocks.size} ativos do /quote/list")
            saveQuietly(cache, stocks)
            return stocks
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failure = e
    }

    val saved = if (useLastLoad) cache.load().withTicker() else emptyList()
    val partial = (failure as? IncompleteQuoteListException)?.partial.orEmpty()
    when {
        // Com a exceção, a falha da Brapi segue chegando ao Crashlytics: sem ela, um token
        // revogado ficaria escondido enquanto houvesse lista salva.
        saved.isNotEmpty() && failure is IncompleteQuoteListException ->
            Log.w(TAG, "Lista de ativos incompleta; servida a última carga (${saved.size} ativos)", failure)
        saved.isNotEmpty() && failure != null ->
            Log.w(TAG, "Brapi sem a lista de ativos; servida a última carga (${saved.size} ativos)", failure)
        saved.isNotEmpty() ->
            Log.w(TAG, "Brapi devolveu a lista de ativos vazia; servida a última carga (${saved.size} ativos)")
        partial.isNotEmpty() ->
            Log.w(TAG, "Lista de ativos incompleta; servidas as páginas lidas (${partial.size} ativos)", failure)
        failure != null -> Log.e(TAG, "Erro ao carregar lista de ativos", failure)
        else -> Log.w(TAG, "Brapi devolveu a lista de ativos vazia")
    }
    return saved.ifEmpty { partial }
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
