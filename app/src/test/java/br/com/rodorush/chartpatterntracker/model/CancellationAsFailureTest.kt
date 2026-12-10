package br.com.rodorush.chartpatterntracker.model

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CancellationAsFailureTest {

    @Test
    fun `Task cancelada com a coroutine ativa vira falha comum`() = runTest {
        val cancelled = CancellationException("Task was cancelled")

        val failure = cancellationAsFailure(cancelled)

        // Sem ser CancellationException, a falha cai no catch genérico de quem chama, que a
        // registra e passa para a próxima fonte.
        assertFalse(failure is CancellationException)
        assertSame(cancelled, failure.cause)
    }

    @Test
    fun `cancelamento da coroutine passa adiante`() = runTest {
        var thrown: Throwable? = null
        val job = launch {
            cancel()
            try {
                cancellationAsFailure(CancellationException("Task was cancelled"))
            } catch (t: Throwable) {
                thrown = t
            }
        }
        job.join()

        assertTrue(thrown is CancellationException)
    }
}
