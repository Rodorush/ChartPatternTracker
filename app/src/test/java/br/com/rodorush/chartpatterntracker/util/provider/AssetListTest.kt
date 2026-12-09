package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.api.BrapiApiService.QuoteListResponse
import br.com.rodorush.chartpatterntracker.api.BrapiApiService.StockQuote
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AssetListTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File
    private lateinit var cache: AssetListCache

    private val petr = quote("PETR4")
    private val vale = quote("VALE3")

    private val wege = quote("WEGE3")

    private fun quote(ticker: String) =
        StockQuote(ticker, "Nome $ticker", 10.0, 1.5, "https://icons.brapi.dev/icons/$ticker.svg")

    private fun page(vararg stocks: StockQuote, hasNextPage: Boolean? = null, totalCount: Int? = null) =
        QuoteListResponse(stocks.toList(), hasNextPage, totalCount)

    @Before
    fun setUp() {
        file = File(folder.root, "brapi_quote_list.json")
        cache = AssetListCache(file)
    }

    @Test
    fun `lista gravada volta igual`() = runTest {
        cache.save(listOf(petr, vale))

        assertEquals(listOf(petr, vale), cache.load())
    }

    @Test
    fun `sem arquivo a lista salva vem vazia`() = runTest {
        assertEquals(emptyList<StockQuote>(), cache.load())
    }

    @Test
    fun `arquivo corrompido vira lista vazia`() = runTest {
        file.writeText("lixo{")
        assertEquals(emptyList<StockQuote>(), cache.load())

        file.writeText("{}")
        assertEquals(emptyList<StockQuote>(), cache.load())
    }

    @Test
    fun `gravar de novo substitui a lista sem deixar o temporario`() = runTest {
        cache.save(listOf(petr, vale))
        cache.save(listOf(vale))

        assertEquals(listOf(vale), cache.load())
        assertFalse(File(folder.root, "brapi_quote_list.json.tmp").exists())
    }

    @Test
    fun `lista da Brapi e devolvida e gravada`() = runTest {
        val result = loadQuoteList({ listOf(petr) }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result)
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `lista da Brapi vale para a tela mesmo sem conseguir grava-la`() = runTest {
        // Um diretório no lugar do arquivo faz o rename do temporário falhar.
        assertTrue(file.mkdir())

        val result = loadQuoteList({ listOf(petr) }, cache, useLastLoad = false)

        assertEquals(listOf(petr), result)
    }

    @Test
    fun `falha da gravacao fora do disco tambem deixa a lista da Brapi na tela`() = runTest {
        // Sem serializeSpecialFloatingPointValues, o Gson recusa NaN com IllegalArgumentException.
        val semPreco = petr.copy(close = Double.NaN)

        val result = loadQuoteList({ listOf(semPreco) }, cache, useLastLoad = false)

        assertEquals(listOf(semPreco), result)
    }

    @Test
    fun `falha da Brapi devolve a ultima carga`() = runTest {
        cache.save(listOf(petr, vale))

        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)

        assertEquals(listOf(petr, vale), result)
    }

    @Test
    fun `falha da Brapi sem lista salva devolve vazia`() = runTest {
        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `lista vazia da Brapi devolve a ultima carga sem apaga-la`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ emptyList() }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result)
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `sem useLastLoad a falha da Brapi devolve vazia mesmo com lista salva`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = false)

        assertTrue(result.isEmpty())
    }

    @Test
    fun `sem useLastLoad a lista da Brapi tambem e gravada`() = runTest {
        loadQuoteList({ listOf(vale) }, cache, useLastLoad = false)

        assertEquals(listOf(vale), cache.load())
    }

    @Test
    fun `entrada nula, sem ticker ou com ticker em branco sai nas duas fontes`() = runTest {
        // O Gson ignora a nulidade do Kotlin, como na resposta real da Brapi.
        val json = """{"stocks":[{"name":"Sem ticker"},null,{"stock":" ","name":"Em branco"},""" +
            """{"stock":"PETR4","name":"Petrobras"}]}"""
        val fromBrapi = Gson().fromJson(json, QuoteListResponse::class.java).stocks.orEmpty()

        val direct = loadQuoteList({ fromBrapi }, cache, useLastLoad = true)
        assertEquals(listOf("PETR4"), direct.map { it.stock })

        file.writeText(json)
        val saved = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)
        assertEquals(listOf("PETR4"), saved.map { it.stock })
    }

    @Test
    fun `cancelamento e relancado em vez de virar lista salva`() = runTest {
        cache.save(listOf(petr))
        val cancellation = CancellationException("tela fechada")

        val e = runCatching {
            loadQuoteList({ throw cancellation }, cache, useLastLoad = true)
        }.exceptionOrNull()

        assertSame(cancellation, e)
    }

    @Test
    fun `paginas sao pedidas em ordem e juntadas ate a ultima`() = runTest {
        val asked = mutableListOf<Int>()

        val result = fetchAllQuotePages { n ->
            asked += n
            if (n == 1) page(petr, hasNextPage = true) else page(vale, hasNextPage = false)
        }

        assertEquals(listOf(1, 2), asked)
        assertEquals(listOf(petr, vale), result)
    }

    @Test
    fun `sem hasNextPage a lista para na primeira pagina`() = runTest {
        for (hasNext in listOf(null, false)) {
            val asked = mutableListOf<Int>()

            val result = fetchAllQuotePages { n -> asked += n; page(petr, hasNextPage = hasNext) }

            assertEquals(listOf(1), asked)
            assertEquals(listOf(petr), result)
        }
    }

    @Test
    fun `pagina vazia com hasNextPage deixa a lista incompleta`() = runTest {
        val asked = mutableListOf<Int>()

        val e = runCatching {
            fetchAllQuotePages { n ->
                asked += n
                if (n == 1) page(petr, hasNextPage = true) else page(hasNextPage = true)
            }
        }.exceptionOrNull()

        assertEquals(listOf(1, 2), asked)
        assertEquals(listOf(petr), (e as IncompleteQuoteListException).partial)
    }

    @Test
    fun `hasNextPage sem fim para no teto de paginas sem gravar a lista`() = runTest {
        cache.save(listOf(petr))
        val asked = mutableListOf<Int>()

        val result = loadQuoteList(
            { fetchAllQuotePages { n -> asked += n; page(quote("T$n"), hasNextPage = true) } },
            cache,
            useLastLoad = false
        )

        assertEquals((1..MAX_QUOTE_LIST_PAGES).toList(), asked)
        assertEquals(MAX_QUOTE_LIST_PAGES, result.size)
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `lista menor que o totalCount vai para a tela e e gravada`() = runTest {
        // Empate de nome na virada da página: a Brapi repetiu VALE3 e deixou WEGE3 de fora.
        val result = loadQuoteList(
            {
                fetchAllQuotePages { n ->
                    if (n == 1) page(petr, vale, hasNextPage = true, totalCount = 3)
                    else page(vale, hasNextPage = false, totalCount = 3)
                }
            },
            cache,
            useLastLoad = true
        )

        assertEquals(listOf(petr, vale), result)
        assertEquals(listOf(petr, vale), cache.load())
    }

    @Test
    fun `ticker repetido entre paginas sai`() = runTest {
        val result = fetchAllQuotePages { n ->
            if (n == 1) page(petr, vale, hasNextPage = true) else page(vale, wege)
        }

        assertEquals(listOf(petr, vale, wege), result)
    }

    @Test
    fun `pagina sem stocks no JSON e falha da pagina`() = runTest {
        // Corpo de erro com status 200: o Gson monta a resposta com stocks nulo.
        val semStocks = Gson().fromJson("""{"error":true}""", QuoteListResponse::class.java)
        assertNull(semStocks.stocks)

        val first = runCatching { fetchAllQuotePages { semStocks } }.exceptionOrNull()
        val second = runCatching {
            fetchAllQuotePages { n -> if (n == 1) page(petr, hasNextPage = true) else semStocks }
        }.exceptionOrNull()

        assertTrue(first is IllegalStateException)
        assertEquals(listOf(petr), (second as IncompleteQuoteListException).partial)
    }

    @Test
    fun `falha da primeira pagina chega como veio e a tela recebe a ultima carga`() = runTest {
        cache.save(listOf(petr, vale))
        val failure = IOException("sem rede")

        val direct = runCatching { fetchAllQuotePages { throw failure } }.exceptionOrNull()
        val result = loadQuoteList(
            { fetchAllQuotePages { throw failure } }, cache, useLastLoad = true
        )

        assertSame(failure, direct)
        assertEquals(listOf(petr, vale), result)
    }

    @Test
    fun `lista incompleta nao e gravada e a tela recebe a lista salva`() = runTest {
        cache.save(listOf(petr, vale, wege))

        val result = loadQuoteList({ failOnSecondPage() }, cache, useLastLoad = true)

        assertEquals(listOf(petr, vale, wege), result)
        assertEquals(listOf(petr, vale, wege), cache.load())
    }

    @Test
    fun `lista incompleta sem lista salva vai para a tela sem ser gravada`() = runTest {
        val result = loadQuoteList({ failOnSecondPage() }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result)
        assertFalse(file.exists())
    }

    @Test
    fun `lista incompleta sem useLastLoad vai para a tela e a salva fica como estava`() = runTest {
        cache.save(listOf(vale, wege))

        val result = loadQuoteList({ failOnSecondPage() }, cache, useLastLoad = false)

        assertEquals(listOf(petr), result)
        assertEquals(listOf(vale, wege), cache.load())
    }

    @Test
    fun `cancelamento na segunda pagina e relancado sem virar lista incompleta`() = runTest {
        cache.save(listOf(vale))
        val cancellation = CancellationException("tela fechada")

        val e = runCatching {
            loadQuoteList(
                {
                    fetchAllQuotePages { n ->
                        if (n == 1) page(petr, hasNextPage = true) else throw cancellation
                    }
                },
                cache,
                useLastLoad = true
            )
        }.exceptionOrNull()

        assertSame(cancellation, e)
        assertEquals(listOf(vale), cache.load())
    }

    private suspend fun failOnSecondPage() = fetchAllQuotePages { n ->
        if (n == 1) page(petr, hasNextPage = true) else throw IOException("sem rede")
    }
}
