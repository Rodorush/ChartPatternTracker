package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.model.PatternItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    private val detectorIds = listOf("1", "9", "49")

    private fun patterns(vararg ids: String) = ids.map { PatternItem(id = it) }

    @Test
    fun `copia com todos os padroes detectados serve mesmo com padrao a mais`() {
        assertTrue(patterns("1", "9", "49").coversDetectors(detectorIds))
        assertTrue(patterns("1", "9", "49", "99").coversDetectors(detectorIds))
    }

    @Test
    fun `copia sem um padrao detectado nao serve`() {
        assertFalse(patterns("1", "9").coversDetectors(detectorIds))
    }

    @Test
    fun `copia vazia nao serve`() {
        assertFalse(patterns().coversDetectors(detectorIds))
        assertFalse(patterns().coversDetectors(emptyList()))
    }

    @Test
    fun `padrao sem detector fica fora da lista`() {
        val listed = patterns("49", "99", "1").withDetectors(detectorIds)

        assertEquals(listOf("49", "1"), listed.map { it.id })
    }

    @Test
    fun `lista so com padroes detectados fica inteira`() {
        val listed = patterns("9", "1", "49").withDetectors(detectorIds)

        assertEquals(listOf("9", "1", "49"), listed.map { it.id })
    }

    @Test
    fun `lista sem padrao detectado fica vazia`() {
        assertTrue(patterns("98", "99").withDetectors(detectorIds).isEmpty())
    }
}
