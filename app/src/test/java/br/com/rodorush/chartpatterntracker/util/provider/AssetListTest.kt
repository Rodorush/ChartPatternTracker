package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.api.QuoteListResponse
import br.com.rodorush.chartpatterntracker.api.StockQuote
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

    /** Lista do servidor, lida da Brapi em [READ_AT]. */
    private fun serverList(vararg stocks: StockQuote) = QuoteList(stocks.toList(), READ_AT)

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
    fun `lista do servidor e devolvida e gravada`() = runTest {
        val result = loadQuoteList({ serverList(petr) }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result.stocks)
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `lista do servidor vale para a tela mesmo sem conseguir grava-la`() = runTest {
        // Um diretório no lugar do arquivo faz o rename do temporário falhar.
        assertTrue(file.mkdir())

        val result = loadQuoteList({ serverList(petr) }, cache, useLastLoad = false)

        assertEquals(listOf(petr), result.stocks)
    }

    @Test
    fun `falha da gravacao fora do disco tambem deixa a lista do servidor na tela`() = runTest {
        // Sem serializeSpecialFloatingPointValues, o Gson recusa NaN com IllegalArgumentException.
        val semPreco = petr.copy(close = Double.NaN)

        val result = loadQuoteList({ serverList(semPreco) }, cache, useLastLoad = false)

        assertEquals(listOf(semPreco), result.stocks)
    }

    @Test
    fun `falha do servidor devolve a ultima carga`() = runTest {
        cache.save(listOf(petr, vale))

        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)

        assertEquals(listOf(petr, vale), result.stocks)
    }

    @Test
    fun `falha do servidor sem lista salva devolve vazia`() = runTest {
        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)

        assertTrue(result.stocks.isEmpty())
    }

    @Test
    fun `lista vazia do servidor devolve a ultima carga sem apaga-la`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ serverList() }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result.stocks)
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `sem useLastLoad a falha do servidor devolve vazia mesmo com lista salva`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = false)

        assertTrue(result.stocks.isEmpty())
    }

    @Test
    fun `sem useLastLoad a lista do servidor tambem e gravada`() = runTest {
        loadQuoteList({ serverList(vale) }, cache, useLastLoad = false)

        assertEquals(listOf(vale), cache.load())
    }

    @Test
    fun `entrada nula, sem ticker ou com ticker em branco sai nas duas fontes`() = runTest {
        // O Gson ignora a nulidade do Kotlin, como na lista salva por uma versão anterior.
        val json = """{"stocks":[{"name":"Sem ticker"},null,{"stock":" ","name":"Em branco"},""" +
            """{"stock":"PETR4","name":"Petrobras"}]}"""
        val fromServer = Gson().fromJson(json, QuoteListResponse::class.java).stocks.orEmpty()

        val direct = loadQuoteList({ QuoteList(fromServer, READ_AT) }, cache, useLastLoad = true)
        assertEquals(listOf("PETR4"), direct.stocks.map { it.stock })

        file.writeText(json)
        val saved = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)
        assertEquals(listOf("PETR4"), saved.stocks.map { it.stock })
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
    fun `lista incompleta nao e gravada e a tela recebe a lista salva`() = runTest {
        cache.save(listOf(petr, vale, wege))

        val result = loadQuoteList({ incompleteList() }, cache, useLastLoad = true)

        assertEquals(listOf(petr, vale, wege), result.stocks)
        assertEquals(listOf(petr, vale, wege), cache.load())
    }

    @Test
    fun `lista incompleta sem lista salva vai para a tela sem ser gravada`() = runTest {
        val result = loadQuoteList({ incompleteList() }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result.stocks)
        assertFalse(file.exists())
    }

    @Test
    fun `lista incompleta sem useLastLoad vai para a tela e a salva fica como estava`() = runTest {
        cache.save(listOf(vale, wege))

        val result = loadQuoteList({ incompleteList() }, cache, useLastLoad = false)

        assertEquals(listOf(petr), result.stocks)
        assertEquals(listOf(vale, wege), cache.load())
    }

    @Test
    fun `recusa pelo teto devolve a ultima carga sem apaga-la`() = runTest {
        cache.save(listOf(petr, vale))

        val result = loadQuoteList({ throw QuoteListRefusedException() }, cache, useLastLoad = true)

        assertEquals(listOf(petr, vale), result.stocks)
        assertEquals(listOf(petr, vale), cache.load())
    }

    @Test
    fun `recusa pelo teto sem useLastLoad devolve vazia`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ throw QuoteListRefusedException() }, cache, useLastLoad = false)

        assertTrue(result.stocks.isEmpty())
        assertEquals(listOf(petr), cache.load())
    }

    @Test
    fun `lista do servidor leva o instante da leitura`() = runTest {
        val result = loadQuoteList({ serverList(petr) }, cache, useLastLoad = false)

        assertEquals(READ_AT, result.fetchedAt)
    }

    @Test
    fun `lista salva vem sem instante, porque o arquivo nao guarda o horario`() = runTest {
        cache.save(listOf(petr))

        val result = loadQuoteList({ throw IOException("sem rede") }, cache, useLastLoad = true)

        assertEquals(listOf(petr), result.stocks)
        assertNull(result.fetchedAt)
    }

    @Test
    fun `lista parcial leva o instante da resposta incompleta`() = runTest {
        val result = loadQuoteList({ incompleteList() }, cache, useLastLoad = false)

        assertEquals(listOf(petr), result.stocks)
        assertEquals(READ_AT, result.fetchedAt)
    }

    @Test
    fun `lista salva no lugar da parcial vem sem o instante da parcial`() = runTest {
        cache.save(listOf(vale))

        val result = loadQuoteList({ incompleteList() }, cache, useLastLoad = true)

        assertEquals(listOf(vale), result.stocks)
        assertNull(result.fetchedAt)
    }

    private fun incompleteList(): Nothing =
        throw IncompleteQuoteListException(listOf(petr), "lista parou na página 2", fetchedAt = READ_AT)

    private companion object {
        /** 19/12/2026 14:32 em Brasília. */
        const val READ_AT = 1_797_701_520_000L
    }
}
