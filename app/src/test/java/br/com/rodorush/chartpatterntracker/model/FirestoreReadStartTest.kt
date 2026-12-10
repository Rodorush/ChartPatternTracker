package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/**
 * As velas de base são as de VALE3 em 1h lidas às 12:53 de 08/12/2026: a das 12:00 em formação
 * e, depois dela, a transitória das 12:35, que é a última do Room.
 */
class FirestoreReadStartTest {

    private fun brt(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, B3Calendar.ZONE).toInstant().toEpochMilli()

    private val forming = brt(2026, 12, 8, 12, 0)
    private val transient = brt(2026, 12, 8, 12, 35)

    @Test
    fun `no intradiario a leitura alcanca a vela em formacao antes da transitoria`() {
        val start = firestoreReadStart(transient, "1h")

        assertEquals(brt(2026, 12, 8, 11, 35), start)
        assertTrue(start <= forming)
    }

    @Test
    fun `transitoria no fim do periodo ainda alcanca a vela em formacao`() {
        // Depois do fechamento, a transitória fica às 17:00, o fim exato da vela das 16:00. As
        // pontas da consulta ao Firestore e do replaceFrom são inclusivas.
        assertEquals(brt(2026, 12, 8, 16, 0), firestoreReadStart(brt(2026, 12, 8, 17, 0), "1h"))
    }

    @Test
    fun `todo tempo intradiario alcanca a vela em formacao`() {
        val formingStart = brt(2026, 12, 8, 11, 0)
        val missed = TimeframeItem.availableTimeframes
            .filter { it.durationMillis < DAY_MS }
            .filterNot { item ->
                // A última cotação 1 s antes do fim da vela é o caso mais distante dela.
                val transientTime = formingStart + item.durationMillis - 1_000L
                firestoreReadStart(transientTime, item.value) <= formingStart
            }
            .map { it.value }

        assertTrue("A leitura começa depois da vela em formação em $missed", missed.isEmpty())
    }

    @Test
    fun `no diario a leitura comeca um dia antes da ultima vela`() {
        assertEquals(brt(2026, 12, 7), firestoreReadStart(brt(2026, 12, 8), "1d"))
    }

    @Test
    fun `room vazio le o firestore desde o inicio`() {
        assertEquals(0L, firestoreReadStart(0L, "1h"))
        assertEquals(0L, firestoreReadStart(0L, "1mo"))
    }

    @Test
    fun `tempo fora da lista comeca na ultima vela`() {
        // 90m é intervalo da Brapi, mas o app não o oferece.
        assertEquals(transient, firestoreReadStart(transient, "90m"))
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60_000L
    }
}
