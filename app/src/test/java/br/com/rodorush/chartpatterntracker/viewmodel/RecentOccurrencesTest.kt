package br.com.rodorush.chartpatterntracker.viewmodel

import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.chartpatterntracker.model.PatternOccurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O modo "Somente nas velas atuais" fica com as ocorrências que terminam na última vela fechada,
 * a da série sobre a qual a detecção rodou, e não na vela em formação que o gráfico mostra.
 */
class RecentOccurrencesTest {

    private val closed = (1L..4L).map { Candlestick(it, 10f, 11f, 9f, 10.5f, 100) }

    @Test
    fun `ocorrencia que termina na ultima vela fechada entra`() {
        val lastTwo = PatternOccurrence(closed.takeLast(2))
        val earlier = PatternOccurrence(closed.subList(1, 3))
        val result = recentOccurrences(mapOf("3" to listOf(earlier, lastTwo)), closed)
        assertEquals(mapOf("3" to listOf(lastTwo)), result)
    }

    @Test
    fun `padrao sem ocorrencia no fim sai`() {
        val earlier = PatternOccurrence(listOf(closed[1]))
        assertTrue(recentOccurrences(mapOf("5" to listOf(earlier)), closed).isEmpty())
    }

    @Test
    fun `serie fechada vazia nao tem ocorrencia recente`() {
        val any = PatternOccurrence(listOf(closed.last()))
        assertTrue(recentOccurrences(mapOf("5" to listOf(any)), emptyList()).isEmpty())
    }
}
