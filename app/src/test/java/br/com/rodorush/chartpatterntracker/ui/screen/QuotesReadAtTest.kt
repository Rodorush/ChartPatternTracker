package br.com.rodorush.chartpatterntracker.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * O horário das Cotações é o da leitura na Brapi, só com a hora quando a leitura é de hoje e com
 * a data quando é de outro dia. O texto esperado sai do próprio formatador curto do locale, porque
 * o desenho dele muda entre a JVM e o Android: aqui se confere a escolha, e não o desenho.
 */
class QuotesReadAtTest {

    private val saoPaulo = ZoneId.of("America/Sao_Paulo")
    private val utc = ZoneId.of("UTC")
    private val locales = listOf("pt-BR", "en-US", "es-ES").map(Locale::forLanguageTag)

    private fun ms(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `leitura de hoje mostra so a hora, nos tres idiomas`() {
        val readAt = ms("2026-12-19T17:32:00Z")
        val now = ms("2026-12-19T17:50:00Z")

        for (locale in locales) {
            val result = formatQuotesReadAt(readAt, now, saoPaulo, locale)

            val expected = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                .format(Instant.ofEpochMilli(readAt).atZone(saoPaulo))
            assertFalse("$locale", result.withDate)
            assertEquals("$locale", expected, result.text)
        }
    }

    @Test
    fun `pt-BR mostra a hora de Brasilia em 24 horas`() {
        val result = formatQuotesReadAt(
            ms("2026-12-19T17:32:00Z"), ms("2026-12-19T17:50:00Z"), saoPaulo, Locale.forLanguageTag("pt-BR")
        )

        assertEquals("14:32", result.text)
    }

    @Test
    fun `leitura de outro dia mostra data e hora, nos tres idiomas`() {
        val readAt = ms("2026-12-18T20:45:00Z")
        val now = ms("2026-12-19T12:00:00Z")

        for (locale in locales) {
            val result = formatQuotesReadAt(readAt, now, saoPaulo, locale)

            val expected = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)
                .format(Instant.ofEpochMilli(readAt).atZone(saoPaulo))
            assertTrue("$locale", result.withDate)
            assertEquals("$locale", expected, result.text)
        }
    }

    @Test
    fun `o fuso decide o dia da leitura`() {
        // 02:00 UTC de 19/12 ainda é 23:00 de 18/12 em Brasília.
        val readAt = ms("2026-12-19T02:00:00Z")
        val now = ms("2026-12-19T12:00:00Z")
        val locale = Locale.forLanguageTag("pt-BR")

        assertFalse(formatQuotesReadAt(readAt, now, utc, locale).withDate)
        assertTrue(formatQuotesReadAt(readAt, now, saoPaulo, locale).withDate)
    }
}
