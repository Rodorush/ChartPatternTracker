package br.com.rodorush.chartpatterntracker.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepSelectionTest {

    private val lista = listOf("PETR4", "VALE3", "WEGE3")

    private fun aGravar(items: List<String>, checks: List<Boolean>, saved: List<String>) =
        selectionToSave(items, checks, saved) { it }

    @Test
    fun `lista ainda vazia nao grava, mesmo com selecao salva`() {
        // Voltar ou Home antes de a lista chegar: a seleção vazia apagaria a salva.
        assertNull(aGravar(items = emptyList(), checks = emptyList(), saved = listOf("PETR4")))
    }

    @Test
    fun `marcacoes que nao cobrem a lista nao gravam`() {
        // Lista recém-chegada, antes da recomposição que cria as marcações dela.
        assertNull(aGravar(items = lista, checks = emptyList(), saved = listOf("PETR4")))
    }

    @Test
    fun `selecao igual a salva nao grava, em qualquer ordem`() {
        assertNull(aGravar(items = lista, checks = listOf(true, false, true), saved = listOf("WEGE3", "PETR4")))
    }

    @Test
    fun `selecao diferente da salva e gravada com os itens marcados`() {
        assertEquals(
            listOf("VALE3", "WEGE3"),
            aGravar(items = lista, checks = listOf(false, true, true), saved = listOf("PETR4"))
        )
    }

    @Test
    fun `desmarcar tudo com a lista carregada grava a selecao vazia`() {
        assertEquals(
            emptyList<String>(),
            aGravar(items = lista, checks = listOf(false, false, false), saved = listOf("PETR4"))
        )
    }
}
