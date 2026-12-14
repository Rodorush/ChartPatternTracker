package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.api.StockQuote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListAssetsResponseTest {

    private val petrItem = mapOf(
        "stock" to "PETR4",
        "name" to "Petrobras",
        "close" to 37.5,
        "change" to -1.2,
        "logo" to "https://icons.brapi.dev/icons/PETR4.svg"
    )
    private val petr = StockQuote("PETR4", "Petrobras", 37.5, -1.2, "https://icons.brapi.dev/icons/PETR4.svg")

    private fun failureOf(data: Any?): Throwable? = runCatching { parseListAssetsResponse(data) }.exceptionOrNull()

    @Test
    fun `lista completa vira os ativos`() {
        val result = parseListAssetsResponse(mapOf("stocks" to listOf(petrItem), "complete" to true))

        assertEquals(listOf(petr), result)
    }

    @Test
    fun `numero inteiro do callable vira Double`() {
        // O SDK entrega o número sem casas decimais como Integer ou Long.
        val item = petrItem + mapOf("close" to 37, "change" to 2L)

        val result = parseListAssetsResponse(mapOf("stocks" to listOf(item), "complete" to true))

        assertEquals(37.0, result.single().close)
        assertEquals(2.0, result.single().change)
    }

    @Test
    fun `campo de outro tipo vira nulo ou nome vazio`() {
        val item = mapOf("stock" to "XPTO3", "name" to 1, "close" to "37", "change" to null, "logo" to 5)

        val result = parseListAssetsResponse(mapOf("stocks" to listOf(item), "complete" to true))

        assertEquals(listOf(StockQuote("XPTO3", "", null, null, null)), result)
    }

    @Test
    fun `item sem ticker, com ticker em branco ou que nao e objeto fica de fora`() {
        val items = listOf(
            mapOf("name" to "Sem ticker"),
            mapOf("stock" to " "),
            mapOf("stock" to 42),
            null,
            "PETR4",
            petrItem
        )

        val result = parseListAssetsResponse(mapOf("stocks" to items, "complete" to true))

        assertEquals(listOf(petr), result)
    }

    @Test
    fun `lista sem complete verdadeiro e incompleta, com os ativos lidos`() {
        for (complete in listOf(false, null, "true")) {
            val failure = failureOf(mapOf("stocks" to listOf(petrItem), "complete" to complete))

            assertTrue("$complete", failure is IncompleteQuoteListException)
            assertEquals(listOf(petr), (failure as IncompleteQuoteListException).partial)
        }
    }

    @Test
    fun `lista vazia e completa volta vazia`() {
        val result = parseListAssetsResponse(mapOf("stocks" to emptyList<Any>(), "complete" to true))

        assertTrue(result.isEmpty())
    }

    @Test
    fun `resposta sem objeto ou sem lista de ativos e falha`() {
        val invalid = listOf(
            null,
            listOf(petrItem),
            mapOf("complete" to true),
            mapOf("stocks" to "PETR4", "complete" to true)
        )
        for (data in invalid) {
            assertTrue("$data", failureOf(data) is IllegalStateException)
        }
    }
}
