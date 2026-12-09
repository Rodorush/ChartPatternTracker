package br.com.rodorush.chartpatterntracker.ui.screen

/**
 * Seleção de um passo da varredura que a tela deve gravar no ViewModel, ou `null` quando não há o
 * que gravar.
 *
 * Nos passos, a seleção vive nas marcações da tela, que se perdem quando ela sai da composição.
 * Gravar cancela a varredura em curso e a refaz, então a seleção igual à [saved] não é gravada.
 * Com a lista [items] ainda vazia, ou recém-chegada e sem a recomposição que cria as [checks]
 * dela, a tela não tem a seleção: gravar a vazia apagaria a salva. A lista carregada com tudo
 * desmarcado grava a seleção vazia, porque aí ela é escolha do usuário.
 *
 * @param checks marcação de cada item de [items], na mesma ordem.
 * @param key identidade do item entre a lista da tela e a salva, como o ticker do ativo. A ordem
 * não conta.
 */
internal fun <T, K> selectionToSave(
    items: List<T>,
    checks: List<Boolean>,
    saved: List<T>,
    key: (T) -> K
): List<T>? {
    if (items.isEmpty() || checks.size != items.size) return null
    val selected = items.filterIndexed { i, _ -> checks[i] }
    return selected.takeIf { it.map(key).toSet() != saved.map(key).toSet() }
}
