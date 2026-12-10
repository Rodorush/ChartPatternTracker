package br.com.rodorush.chartpatterntracker.util.provider

import org.junit.Assert.assertEquals
import org.junit.Test

class CacheFirstReadTest {

    private val results = mutableListOf<String?>()
    private var serverReads = 0

    private fun read(cache: String?, server: ((String?) -> Unit) -> Unit) {
        readCacheFirst(
            readCache = { onRead -> onRead(cache) },
            readServer = { onRead ->
                serverReads++
                server(onRead)
            },
            onResult = { results += it }
        )
    }

    @Test
    fun `com a copia local entrega a copia e o servidor so a atualiza`() {
        read(cache = "cópia") { onRead -> onRead("servidor") }

        assertEquals(listOf<String?>("cópia"), results)
        assertEquals(1, serverReads)
    }

    @Test
    fun `sem a copia local entrega o servidor`() {
        read(cache = null) { onRead -> onRead("servidor") }

        assertEquals(listOf<String?>("servidor"), results)
        assertEquals(1, serverReads)
    }

    @Test
    fun `sem a copia local e com o servidor falhando entrega null`() {
        read(cache = null) { onRead -> onRead(null) }

        assertEquals(listOf<String?>(null), results)
    }

    @Test
    fun `servidor que nao responde nao segura a copia local`() {
        read(cache = "cópia") { /* sem rede: nunca responde */ }

        assertEquals(listOf<String?>("cópia"), results)
        assertEquals(1, serverReads)
    }
}
