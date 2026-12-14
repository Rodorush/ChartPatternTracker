package br.com.rodorush.chartpatterntracker.model

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExhaustedQuotaTest {

    private val quota = ExhaustedQuota()
    private var calls = 0

    private val user = "uid-a"
    private val now = 1_000_000L
    private val retryAfter = 60_000L

    /** Simula a `updateCandlesticks` recusando pela cota, com o prazo até ela virar. */
    private fun refuse(retryAfterMs: Long?): Nothing {
        calls++
        throw DailyQuotaExceededException(retryAfterMs, RuntimeException("resource-exhausted"))
    }

    private fun answer(): String {
        calls++
        return "velas"
    }

    @Test
    fun `sem recusa anterior chama a funcao`() = runTest {
        assertEquals("velas", quota.guard(user, now) { answer() })
        assertEquals(1, calls)
    }

    @Test
    fun `recusa com prazo repassa a excecao e bloqueia as chamadas dentro dele`() = runTest {
        val first = runCatching { quota.guard(user, now) { refuse(retryAfter) } }.exceptionOrNull()
        assertTrue(first is DailyQuotaExceededException)

        val e = runCatching { quota.guard(user, now + retryAfter - 1) { answer() } }.exceptionOrNull()

        assertEquals(1, calls)
        assertTrue(e is DailyQuotaExceededException)
        val blocked = e as? DailyQuotaExceededException
        assertNull(blocked?.cause)
        assertNull(blocked?.retryAfterMs)
    }

    @Test
    fun `outra conta no mesmo processo nao herda a cota esgotada`() = runTest {
        runCatching { quota.guard(user, now) { refuse(retryAfter) } }

        assertEquals("velas", quota.guard("uid-b", now + 1) { answer() })
        assertEquals(2, calls)
    }

    @Test
    fun `passado o prazo chama a funcao de novo`() = runTest {
        runCatching { quota.guard(user, now) { refuse(retryAfter) } }

        assertEquals("velas", quota.guard(user, now + retryAfter) { answer() })
        assertEquals(2, calls)
    }

    @Test
    fun `recusa sem prazo nao bloqueia`() = runTest {
        runCatching { quota.guard(user, now) { refuse(null) } }

        quota.guard(user, now + 1) { answer() }

        assertEquals(2, calls)
    }

    @Test
    fun `outra falha nao bloqueia`() = runTest {
        val failure = IllegalStateException("internal")
        val e = runCatching { quota.guard<String>(user, now) { calls++; throw failure } }.exceptionOrNull()
        assertSame(failure, e)

        quota.guard(user, now + 1) { answer() }

        assertEquals(2, calls)
    }

    @Test
    fun `a recusa por plano nao bloqueia a cota`() = runTest {
        runCatching {
            quota.guard<String>(user, now) {
                calls++
                throw IntervalNotInPlanException("WEGE3", "1wk", RuntimeException("failed-precondition"))
            }
        }

        quota.guard(user, now + 1) { answer() }

        assertEquals(2, calls)
    }
}
