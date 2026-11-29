package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolve em [scope], fora do caminho de quem pede, a URL da imagem de cada padrão e publica as
 * resolvidas em [urls].
 *
 * Sem rede, o Storage leva cerca de 2 min para desistir de cada busca. Por isso [request] nunca
 * espera a busca: a varredura segue para o próximo par, e a imagem aparece quando chegar.
 *
 * @param load busca a URL da imagem do padrão e devolve `null` quando não consegue, sem lançar:
 * roda solto em [scope], e a exceção que escapasse derrubaria o app.
 */
internal class PatternImageUrls(
    private val scope: CoroutineScope,
    private val load: suspend (patternId: String) -> String?
) {
    private val _urls = MutableStateFlow<Map<String, String>>(emptyMap())

    /** URL da imagem por id do padrão, só dos padrões cuja busca já deu certo. */
    val urls: StateFlow<Map<String, String>> = _urls

    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    /**
     * Pede a URL da imagem de [patternId] e volta na hora. Não busca de novo o padrão já resolvido
     * nem o que tem busca em curso; o que falhou volta a ser buscado no próximo pedido.
     */
    fun request(patternId: String) {
        if (patternId in _urls.value || !inFlight.add(patternId)) return
        scope.launch {
            try {
                load(patternId)?.let { url -> _urls.update { it + (patternId to url) } }
            } finally {
                inFlight.remove(patternId)
            }
        }
    }
}
