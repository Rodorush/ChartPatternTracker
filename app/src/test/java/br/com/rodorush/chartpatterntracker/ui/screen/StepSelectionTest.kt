package br.com.rodorush.chartpatterntracker.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepSelectionTest {

    private val lista = listOf("PETR4", "VALE3", "WEGE3")

    private fun aGravar(items: List<String>, checked: Set<String>, saved: List<String>) =
        selectionToSave(items, checked, saved) { it }

    @Test
    fun `lista ainda vazia nao grava, mesmo com selecao salva`() {
        // Voltar ou Home antes de a lista chegar: a seleção vazia apagaria a salva.
        assertNull(aGravar(items = emptyList(), checked = setOf("PETR4"), saved = listOf("PETR4")))
    }

    @Test
    fun `chave marcada fora da lista nao entra na selecao gravada`() {
        // A salva tem um ativo que a lista da tela não traz mais: ele sai da seleção gravada.
        assertEquals(
            listOf("PETR4"),
            aGravar(items = lista, checked = setOf("PETR4", "ITUB4"), saved = listOf("PETR4", "ITUB4"))
        )
    }

    @Test
    fun `selecao igual a salva nao grava, em qualquer ordem`() {
        assertNull(aGravar(items = lista, checked = setOf("PETR4", "WEGE3"), saved = listOf("WEGE3", "PETR4")))
    }

    @Test
    fun `selecao diferente da salva e gravada com os itens marcados`() {
        assertEquals(
            listOf("VALE3", "WEGE3"),
            aGravar(items = lista, checked = setOf("WEGE3", "VALE3"), saved = listOf("PETR4"))
        )
    }

    @Test
    fun `desmarcar tudo com a lista carregada grava a selecao vazia`() {
        assertEquals(
            emptyList<String>(),
            aGravar(items = lista, checked = emptySet(), saved = listOf("PETR4"))
        )
    }
}
