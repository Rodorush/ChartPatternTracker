package br.com.rodorush.chartpatterntracker.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/**
 * O preço das Cotações é sempre em real, e o idioma do app só decide a posição do símbolo e os
 * separadores. O espaço entre símbolo e número é o comum, para a coluna estreita quebrar ali. Os
 * valores ficam abaixo de mil no es-ES, onde o agrupamento de milhar muda entre a JVM e o
 * Android.
 */
class PriceFormatTest {

    private fun preco(valor: Double, idioma: String) = formatBrl(valor, Locale.forLanguageTag(idioma))

    @Test
    fun `pt-BR leva o simbolo na frente e virgula decimal`() {
        assertEquals("R$ 12,34", preco(12.34, "pt-BR"))
        assertEquals("R$ 1.234,50", preco(1234.5, "pt-BR"))
    }

    @Test
    fun `en-US leva o simbolo do real na frente e ponto decimal`() {
        assertEquals("R$12.34", preco(12.34, "en-US"))
        assertEquals("R$1,234.50", preco(1234.5, "en-US"))
    }

    @Test
    fun `es-ES leva o simbolo do real depois e virgula decimal`() {
        assertEquals("12,34 R$", preco(12.34, "es-ES"))
    }

    @Test
    fun `sempre duas casas decimais`() {
        assertEquals("R$ 7,00", preco(7.0, "pt-BR"))
        assertEquals("R$ 0,05", preco(0.049, "pt-BR"))
    }
}
