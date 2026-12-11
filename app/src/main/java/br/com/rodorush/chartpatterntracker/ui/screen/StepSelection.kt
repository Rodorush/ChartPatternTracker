package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Marcações de um passo da varredura, pela chave de cada item, como o ticker do ativo.
 *
 * Ficam no estado salvo da tela, e não num `remember`, para sobreviver à recriação da Activity
 * com o passo aberto, como na troca de tema, de idioma ou do tamanho da fonte: o ViewModel
 * sobrevive a ela, mas a composição recomeça do zero. Começam da seleção [savedKeys], gravada no
 * ViewModel, e voltam a ela quando ela muda. A lista de itens do passo não conta: ela recomeça
 * vazia depois da recriação e carrega em seguida, e as marcações não podem voltar à seleção
 * gravada nesse meio-tempo.
 */
@Composable
internal fun rememberStepChecks(savedKeys: List<String>): MutableState<Set<String>> =
    rememberSaveable(savedKeys, stateSaver = CheckedKeysSaver) { mutableStateOf(savedKeys.toSet()) }

private val CheckedKeysSaver = Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() }
)

/**
 * Seleção de um passo da varredura que a tela deve gravar no ViewModel, ou `null` quando não há o
 * que gravar.
 *
 * Nos passos, a seleção vive nas marcações da tela até um ponto de saída. Gravar cancela a
 * varredura em curso e a refaz, então a seleção igual à [saved] não é gravada. Com a lista [items]
 * ainda vazia, a tela não tem a seleção: gravar a vazia apagaria a salva. A lista carregada com
 * tudo desmarcado grava a seleção vazia, porque aí ela é escolha do usuário.
 *
 * @param checked chaves marcadas na tela. A que não está em [items] não entra na seleção gravada.
 * @param key identidade do item entre a lista da tela e a salva, como o ticker do ativo. A ordem
 * não conta.
 */
internal fun <T, K> selectionToSave(
    items: List<T>,
    checked: Set<K>,
    saved: List<T>,
    key: (T) -> K
): List<T>? {
    if (items.isEmpty()) return null
    val selected = items.filter { key(it) in checked }
    return selected.takeIf { it.map(key).toSet() != saved.map(key).toSet() }
}
