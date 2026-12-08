package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCandlesticksResponseTest {

    private val calledAt = 1_000L
    private val serverFetchedAt = 900L

    /** Item como a função devolve: `functions/candles.js`, com os números vindos da Brapi. */
    private fun item(time: Long, open: Any? = 10.0, volume: Any? = 100) = mapOf(
        "time" to time,
        "open" to open,
        "high" to 11.0,
        "low" to 9.0,
        "close" to 10.5,
        "volume" to volume,
        "fetchedAt" to serverFetchedAt
    )

    private fun failureOf(data: Any?): Throwable? =
        runCatching { parseUpdateCandlesticksResponse(data, calledAt) }.exceptionOrNull()

    @Test
    fun `lista vazia vira serie vazia com o carimbo da chamada`() {
        val response = parseUpdateCandlesticksResponse(emptyList<Any>(), calledAt)

        assertTrue(response.remote.candles.isEmpty())
        assertEquals(calledAt, response.remote.fetchedAt)
        assertEquals(0, response.discarded)
    }

    @Test
    fun `velas validas trazem o carimbo do servidor`() {
        val response = parseUpdateCandlesticksResponse(listOf(item(1), item(2)), calledAt)

        assertEquals(listOf(1L, 2L), response.remote.candles.map { it.time })
        assertEquals(serverFetchedAt, response.remote.fetchedAt)
        assertEquals(0, response.discarded)
        assertEquals(Candlestick(1, 10f, 11f, 9f, 10.5f, 100), response.remote.candles.first())
    }

    @Test
    fun `resposta que nao e lista e falha`() {
        assertEquals(IllegalStateException::class.java, failureOf(null)?.javaClass)
        assertEquals(IllegalStateException::class.java, failureOf(mapOf("time" to 1L))?.javaClass)
    }

    @Test
    fun `lista com itens e nenhuma vela valida e falha, nao serie vazia`() {
        val e = failureOf(listOf(item(1, open = null), "texto"))

        assertEquals(IllegalStateException::class.java, e?.javaClass)
    }

    @Test
    fun `item invalido no meio e descartado e contado`() {
        val response = parseUpdateCandlesticksResponse(
            listOf(item(1), item(2, open = "10"), null, item(3)),
            calledAt
        )

        assertEquals(listOf(1L, 3L), response.remote.candles.map { it.time })
        assertEquals(2, response.discarded)
    }

    @Test
    fun `resposta com item invalido nao e completa`() {
        val partial = parseUpdateCandlesticksResponse(listOf(item(1), item(2, open = "10"), item(3)), calledAt)
        val whole = parseUpdateCandlesticksResponse(listOf(item(1), item(3)), calledAt)

        assertEquals(false, partial.remote.complete)
        assertEquals(true, whole.remote.complete)
    }

    @Test
    fun `vela sem volume e aceita`() {
        val response = parseUpdateCandlesticksResponse(listOf(item(1, volume = null)), calledAt)

        assertEquals(null, response.remote.candles.single().volume)
        assertEquals(0, response.discarded)
    }
}
