package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Os trabalhos rodam no backgroundScope: o runTest não espera por ele, e um teste que falha com
// um trabalho preso em NonCancellable termina em vez de travar a suíte.
@OptIn(ExperimentalCoroutinesApi::class)
class ExclusiveJobTest {

    /** Trecho que não atende ao cancelamento até [release] ser completado, como I/O bloqueante. */
    private suspend fun uncancellable(release: CompletableDeferred<Unit>) {
        withContext(NonCancellable) { release.await() }
    }

    @Test
    fun `cancelado que termina depois nao desliga o running do novo`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val releaseOld = CompletableDeferred<Unit>()
        val releaseNew = CompletableDeferred<Unit>()
        exclusive.start { uncancellable(releaseOld) }
        runCurrent()

        exclusive.cancel()
        assertFalse(exclusive.running.value)
        exclusive.start { releaseNew.await() }
        assertTrue(exclusive.running.value)

        releaseOld.complete(Unit)
        runCurrent()
        assertTrue(exclusive.running.value)

        releaseNew.complete(Unit)
        runCurrent()
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `novo so comeca depois que o cancelado termina`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val events = mutableListOf<String>()
        val releaseOld = CompletableDeferred<Unit>()
        exclusive.start {
            try {
                uncancellable(releaseOld)
            } finally {
                events += "velho terminou"
            }
        }
        runCurrent()

        exclusive.cancel()
        exclusive.start { events += "novo começou" }
        runCurrent()
        assertEquals(emptyList<String>(), events)

        releaseOld.complete(Unit)
        runCurrent()
        assertEquals(listOf("velho terminou", "novo começou"), events)
    }

    @Test
    fun `start com trabalho em curso e ignorado`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val release = CompletableDeferred<Unit>()
        var secondRan = false
        assertTrue(exclusive.start { release.await() })
        runCurrent()

        assertFalse(exclusive.start { secondRan = true })

        release.complete(Unit)
        runCurrent()
        assertFalse(secondRan)
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `cancelar sem iniciar outro desliga o running`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        exclusive.start { CompletableDeferred<Unit>().await() }
        runCurrent()

        exclusive.cancel()
        assertFalse(exclusive.running.value)
        runCurrent()
        assertFalse(exclusive.running.value)
        assertFalse(exclusive.isActive)
    }

    @Test
    fun `cancelar o novo durante a espera pelo velho nao roda o bloco`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val releaseOld = CompletableDeferred<Unit>()
        var newRan = false
        exclusive.start { uncancellable(releaseOld) }
        runCurrent()
        exclusive.cancel()
        exclusive.start { newRan = true }
        runCurrent()

        exclusive.cancel()
        releaseOld.complete(Unit)
        runCurrent()
        assertFalse(newRan)
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `novo espera todos os cancelados ainda vivos, nao so o ultimo`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val releaseFirst = CompletableDeferred<Unit>()
        var thirdRan = false
        exclusive.start { uncancellable(releaseFirst) }
        runCurrent()
        exclusive.cancel()
        exclusive.start { }
        runCurrent()
        exclusive.cancel()

        exclusive.start { thirdRan = true }
        runCurrent()
        assertFalse(thirdRan)
        assertTrue(exclusive.running.value)

        releaseFirst.complete(Unit)
        runCurrent()
        assertTrue(thirdRan)
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `start em escopo cancelado nao deixa o running ligado`() {
        val exclusive = ExclusiveJob(CoroutineScope(Job().apply { cancel() }))
        exclusive.start { }

        assertFalse(exclusive.running.value)
        assertFalse(exclusive.isActive)
    }

    @Test
    fun `bloco que termina sem suspender desliga o running`() = runTest(UnconfinedTestDispatcher()) {
        // O despachante imediato reproduz o Dispatchers.Main.immediate do viewModelScope: o bloco
        // roda e termina dentro do próprio start.
        val exclusive = ExclusiveJob(backgroundScope)
        exclusive.start { }

        assertFalse(exclusive.running.value)
        assertFalse(exclusive.isActive)
    }

    @Test
    fun `replace cancela o trabalho em curso e roda o novo`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val events = mutableListOf<String>()
        exclusive.start {
            try {
                CompletableDeferred<Unit>().await()
                events += "velho chegou ao fim"
            } finally {
                events += "velho terminou"
            }
        }
        runCurrent()

        assertTrue(exclusive.replace("novo") { events += "novo rodou" })
        runCurrent()
        assertEquals(listOf("velho terminou", "novo rodou"), events)
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `replace nao desliga o running na troca`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            exclusive.running.collect { values += it }
        }
        val releaseOld = CompletableDeferred<Unit>()
        val releaseNew = CompletableDeferred<Unit>()
        exclusive.start { uncancellable(releaseOld) }
        runCurrent()

        exclusive.replace("novo") { releaseNew.await() }
        releaseOld.complete(Unit)
        runCurrent()
        assertTrue(exclusive.running.value)

        releaseNew.complete(Unit)
        runCurrent()
        // Sem um false entre os dois true: o spinner não pisca na troca.
        assertEquals(listOf(false, true, false), values)
    }

    @Test
    fun `replace nao desliga o running quando o cancelado termina dentro do cancel`() =
        runTest(UnconfinedTestDispatcher()) {
            // Com o despachante imediato, como o Dispatchers.Main.immediate, o trabalho suspenso
            // num ponto que atende ao cancelamento termina dentro do próprio cancel.
            val exclusive = ExclusiveJob(backgroundScope)
            val values = mutableListOf<Boolean>()
            backgroundScope.launch { exclusive.running.collect { values += it } }
            val releaseNew = CompletableDeferred<Unit>()
            exclusive.start { CompletableDeferred<Unit>().await() }

            exclusive.replace("novo") { releaseNew.await() }
            assertEquals(listOf(false, true), values)

            releaseNew.complete(Unit)
            assertEquals(listOf(false, true, false), values)
        }

    @Test
    fun `replace so comeca o novo depois que o cancelado termina`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        var data = "inicial"
        val releaseOld = CompletableDeferred<Unit>()
        exclusive.start {
            uncancellable(releaseOld)
            // Gravação do cancelado depois de um trecho que não atende ao cancelamento.
            data = "velho"
        }
        runCurrent()

        exclusive.replace("novo") { data = "novo" }
        runCurrent()
        assertEquals("inicial", data)

        releaseOld.complete(Unit)
        runCurrent()
        assertEquals("novo", data)
    }

    @Test
    fun `replace sem trabalho em curso funciona como start`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val release = CompletableDeferred<Unit>()
        assertTrue(exclusive.replace("novo") { release.await() })
        runCurrent()
        assertTrue(exclusive.running.value)
        assertTrue(exclusive.isActive)

        release.complete(Unit)
        runCurrent()
        assertFalse(exclusive.running.value)
        assertFalse(exclusive.isActive)
    }

    @Test
    fun `replace com bloco que termina sem suspender desliga o running`() =
        runTest(UnconfinedTestDispatcher()) {
            val exclusive = ExclusiveJob(backgroundScope)
            exclusive.start { CompletableDeferred<Unit>().await() }

            exclusive.replace("novo") { }

            assertFalse(exclusive.running.value)
            assertFalse(exclusive.isActive)
        }

    @Test
    fun `replace com a mesma chave em curso nao recomeca`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        val release = CompletableDeferred<Unit>()
        var firstFinished = false
        var secondRan = false
        exclusive.replace(listOf("PETR4", "1d")) {
            release.await()
            firstFinished = true
        }
        runCurrent()

        assertFalse(exclusive.replace(listOf("PETR4", "1d")) { secondRan = true })
        runCurrent()
        assertTrue(exclusive.isActive)
        assertTrue(exclusive.running.value)

        release.complete(Unit)
        runCurrent()
        assertTrue(firstFinished)
        assertFalse(secondRan)
        assertFalse(exclusive.running.value)
    }

    @Test
    fun `replace com outra chave cancela o em curso`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        var firstFinished = false
        var secondRan = false
        exclusive.replace("PETR4") {
            CompletableDeferred<Unit>().await()
            firstFinished = true
        }
        runCurrent()

        assertTrue(exclusive.replace("VALE3") { secondRan = true })
        runCurrent()
        assertFalse(firstFinished)
        assertTrue(secondRan)
    }

    @Test
    fun `replace com a mesma chave depois do fim recomeca`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        var runs = 0
        exclusive.replace("PETR4") { runs++ }
        runCurrent()

        assertTrue(exclusive.replace("PETR4") { runs++ })
        runCurrent()
        assertEquals(2, runs)
    }

    @Test
    fun `replace com a mesma chave depois do cancel recomeca`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        var secondRan = false
        exclusive.replace("PETR4") { CompletableDeferred<Unit>().await() }
        runCurrent()
        exclusive.cancel()

        assertTrue(exclusive.replace("PETR4") { secondRan = true })
        runCurrent()
        assertTrue(secondRan)
    }

    @Test
    fun `replace troca o trabalho comecado pelo start`() = runTest {
        val exclusive = ExclusiveJob(backgroundScope)
        var firstFinished = false
        var secondRan = false
        exclusive.start {
            CompletableDeferred<Unit>().await()
            firstFinished = true
        }
        runCurrent()

        assertTrue(exclusive.replace("PETR4") { secondRan = true })
        runCurrent()
        assertFalse(firstFinished)
        assertTrue(secondRan)
    }
}
