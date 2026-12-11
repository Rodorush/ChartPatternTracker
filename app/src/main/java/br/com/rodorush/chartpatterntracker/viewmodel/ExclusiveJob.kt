package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Roda um trabalho por vez em [scope] e diz em [running] se há um em curso.
 *
 * O trabalho cancelado só termina quando alcança um ponto de suspensão que atende ao
 * cancelamento, o que pode demorar. Por isso o trabalho novo espera o cancelado terminar antes de
 * começar, e só o trabalho atual desliga [running] ao terminar: sem isso, o cancelado desligaria
 * o indicador de um trabalho novo ainda em curso.
 */
internal class ExclusiveJob(private val scope: CoroutineScope) {
    private val _running = MutableStateFlow(false)

    /**
     * Ligado desde o [start] ou o [replace] até o trabalho atual terminar ou ser cancelado por
     * [cancel].
     */
    val running: StateFlow<Boolean> = _running

    private var current: Job? = null

    /** Chave do [replace] que começou o trabalho atual; `null` quando ele veio do [start]. */
    private var currentKey: Any? = null

    /** `true` enquanto o trabalho atual não terminou nem foi cancelado. */
    val isActive: Boolean get() = current?.isActive == true

    /**
     * Começa [block], a não ser que outro trabalho esteja em curso. Os trabalhos cancelados que
     * ainda não terminaram são esperados antes de [block] começar, e [running] fica ligado
     * durante a espera.
     *
     * @return `false` quando havia um trabalho em curso e [block] não foi iniciado.
     */
    fun start(block: suspend CoroutineScope.() -> Unit): Boolean {
        if (isActive) return false
        launchAfter(current, key = null, block)
        return true
    }

    /**
     * Começa [block] no lugar do trabalho em curso, que é cancelado: o mais recente vence. A
     * exceção é o trabalho em curso com a mesma [key], que segue sem [block] começar, porque
     * daria o mesmo resultado.
     *
     * Como em [start], [block] só começa depois que o cancelado termina, para o cancelado não
     * gravar por cima dele. [running] segue ligado da troca até [block] terminar.
     *
     * @param key identifica o pedido: dois pedidos com chaves iguais por `equals` são o mesmo.
     * @return `false` quando o trabalho em curso tem a mesma [key] e [block] não foi iniciado.
     */
    fun replace(key: Any, block: suspend CoroutineScope.() -> Unit): Boolean {
        if (isActive && key == currentKey) return false
        val previous = current
        launchAfter(previous, key, block)
        // Cancelado depois de o novo virar o atual: com o Dispatchers.Main.immediate, o trabalho
        // suspenso num ponto que atende ao cancelamento termina dentro do próprio cancel, e o
        // aviso de término dele desligaria running se ainda fosse o atual.
        previous?.cancel()
        return true
    }

    /** Cancela o trabalho em curso e desliga [running] na hora, sem esperar o término dele. */
    fun cancel() {
        current?.cancel()
        _running.value = false
    }

    /** Começa [block] como o trabalho atual, depois que [previous] terminar. */
    private fun launchAfter(
        previous: Job?,
        key: Any?,
        block: suspend CoroutineScope.() -> Unit
    ) {
        val job = scope.launch(start = CoroutineStart.LAZY) {
            // A espera não atende ao cancelamento: o trabalho cancelado durante ela só termina
            // depois do anterior, e quem vier em seguida espera a fila inteira, não só ele.
            withContext(NonCancellable) { previous?.join() }
            ensureActive()
            block()
        }
        // Guardado e com o aviso de término registrado antes de rodar: com o
        // Dispatchers.Main.immediate, um bloco que termina sem suspender, ou o job lançado em
        // escopo já cancelado, terminaria antes e deixaria running ligado.
        current = job
        currentKey = key
        _running.value = true
        job.invokeOnCompletion { if (current === job) _running.value = false }
        job.start()
    }
}
