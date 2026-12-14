package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O código vai pelo nome, como em [IntervalNotInPlanTest]. O prazo chega no `details` como o SDK
 * decodificou o número do JSON.
 */
class DailyQuotaTest {

    private val quotaDetails = mapOf("reason" to DAILY_QUOTA_REASON, "retryAfterMs" to 60_000)

    @Test
    fun `resource exhausted com o reason da cota e recusa por cota`() {
        assertTrue(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", quotaDetails))
        assertTrue(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", mapOf("reason" to DAILY_QUOTA_REASON)))
    }

    @Test
    fun `resource exhausted sem o reason da cota nao e recusa por cota`() {
        // Como o 429 da sobrecarga da função, que não pode parar as chamadas até a meia-noite.
        assertFalse(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", null))
        assertFalse(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", emptyMap<String, Any>()))
        assertFalse(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", mapOf("reason" to PLAN_INTERVAL_REASON)))
        assertFalse(isDailyQuotaExceeded("RESOURCE_EXHAUSTED", DAILY_QUOTA_REASON))
    }

    @Test
    fun `outros codigos com o reason da cota nao sao recusa por cota`() {
        for (code in listOf("FAILED_PRECONDITION", "INTERNAL", "UNAVAILABLE", "UNAUTHENTICATED")) {
            assertFalse(code, isDailyQuotaExceeded(code, quotaDetails))
        }
    }

    @Test
    fun `o prazo vale em Integer, Long e Double`() {
        assertEquals(60_000L, retryAfterOf(mapOf("retryAfterMs" to 60_000)))
        assertEquals(43_065_201L, retryAfterOf(mapOf("retryAfterMs" to 43_065_201L)))
        assertEquals(43_065_201L, retryAfterOf(mapOf("retryAfterMs" to 43_065_201.0)))
    }

    @Test
    fun `o prazo vai de 1 ms a 24 h`() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(1L, retryAfterOf(mapOf("retryAfterMs" to 1)))
        assertEquals(day, retryAfterOf(mapOf("retryAfterMs" to day)))
        assertNull(retryAfterOf(mapOf("retryAfterMs" to day + 1)))
        assertNull(retryAfterOf(mapOf("retryAfterMs" to 0)))
        assertNull(retryAfterOf(mapOf("retryAfterMs" to -5_000)))
    }

    @Test
    fun `prazo ausente ou que nao e numero fica nulo`() {
        assertNull(retryAfterOf(null))
        assertNull(retryAfterOf(mapOf("reason" to DAILY_QUOTA_REASON)))
        assertNull(retryAfterOf(mapOf("retryAfterMs" to "60000")))
        assertNull(retryAfterOf(listOf(60_000)))
    }
}
