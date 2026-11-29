package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// As buscas rodam no backgroundScope: o runTest não espera por ele, e uma busca que nunca termina
// não trava a suíte.
@OptIn(ExperimentalCoroutinesApi::class)
class PatternImageUrlsTest {

    @Test
    fun `request volta sem esperar a busca e a URL sai quando ela termina`() = runTest {
        val release = CompletableDeferred<String?>()
        val images = PatternImageUrls(backgroundScope) { release.await() }

        images.request("9")
        runCurrent()
        assertTrue(images.urls.value.isEmpty())

        release.complete("https://img/9.gif")
        runCurrent()
        assertEquals(mapOf("9" to "https://img/9.gif"), images.urls.value)
    }

    @Test
    fun `com busca em curso o mesmo padrao nao e buscado de novo`() = runTest {
        val calls = mutableListOf<String>()
        val release = CompletableDeferred<String?>()
        val images = PatternImageUrls(backgroundScope) { id ->
            calls += id
            release.await()
        }

        images.request("9")
        runCurrent()
        images.request("9")
        images.request("3")
        runCurrent()

        assertEquals(listOf("9", "3"), calls)
    }

    @Test
    fun `padrao que falhou volta a ser buscado no proximo pedido`() = runTest {
        var calls = 0
        val images = PatternImageUrls(backgroundScope) {
            calls++
            if (calls == 1) null else "https://img/9.gif"
        }

        images.request("9")
        runCurrent()
        assertTrue(images.urls.value.isEmpty())

        images.request("9")
        runCurrent()
        assertEquals(2, calls)
        assertEquals(mapOf("9" to "https://img/9.gif"), images.urls.value)
    }

    @Test
    fun `padrao resolvido nao e buscado de novo`() = runTest {
        var calls = 0
        val images = PatternImageUrls(backgroundScope) {
            calls++
            "https://img/9.gif"
        }

        images.request("9")
        runCurrent()
        images.request("9")
        runCurrent()

        assertEquals(1, calls)
    }
}
