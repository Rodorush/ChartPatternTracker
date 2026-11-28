package br.com.rodorush.chartpatterntracker.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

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

    /** Ligado desde o [start] até o trabalho atual terminar ou ser cancelado por [cancel]. */
    val running: StateFlow<Boolean> = _running

    private var current: Job? = null

    /** `true` enquanto o trabalho atual não terminou nem foi cancelado. */
    val isActive: Boolean get() = current?.isActive == true

    /**
     * Começa [block], a não ser que outro trabalho esteja em curso. Um trabalho cancelado que
     * ainda não terminou é esperado antes de [block] começar, e [running] fica ligado durante a
     * espera.
     *
     * @return `false` quando havia um trabalho em curso e [block] não foi iniciado.
     */
    fun start(block: suspend CoroutineScope.() -> Unit): Boolean {
        if (isActive) return false
        val previous = current
        // Começa preguiçoso para estar em current antes de rodar: com o Dispatchers.Main.immediate,
        // um bloco que termina sem suspender chegaria ao finally antes da atribuição e deixaria
        // running ligado.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                previous?.join()
                block()
            } finally {
                if (current === coroutineContext.job) _running.value = false
            }
        }
        current = job
        _running.value = true
        job.start()
        return true
    }

    /** Cancela o trabalho em curso e desliga [running] na hora, sem esperar o término dele. */
    fun cancel() {
        current?.cancel()
        _running.value = false
    }
}
