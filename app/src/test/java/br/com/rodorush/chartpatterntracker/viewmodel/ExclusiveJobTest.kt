package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExclusiveJobTest {

    /** Trecho que não atende ao cancelamento até [release] ser completado, como I/O bloqueante. */
    private suspend fun uncancellable(release: CompletableDeferred<Unit>) {
        withContext(NonCancellable) { release.await() }
    }

    @Test
    fun `cancelado que termina depois nao desliga o running do novo`() = runTest {
        val exclusive = ExclusiveJob(this)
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
        val exclusive = ExclusiveJob(this)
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
        val exclusive = ExclusiveJob(this)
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
        val exclusive = ExclusiveJob(this)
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
        val exclusive = ExclusiveJob(this)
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
    fun `bloco que termina sem suspender desliga o running`() = runTest(UnconfinedTestDispatcher()) {
        // O despachante imediato reproduz o Dispatchers.Main.immediate do viewModelScope: o bloco
        // roda e termina dentro do próprio start.
        val exclusive = ExclusiveJob(this)
        exclusive.start { }

        assertFalse(exclusive.running.value)
        assertFalse(exclusive.isActive)
    }
}
