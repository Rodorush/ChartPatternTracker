package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Enquadramento do gráfico guardado para o giro da tela: só faixa válida entra, e o estado salvo
 * devolve a mesma faixa ao gráfico recriado.
 */
class ChartViewportTest {

    private val scope = SaverScope { true }

    private fun salvaERestaura(viewport: ChartViewport): ChartViewport? {
        val salvo = with(ChartViewport.Saver) { scope.save(viewport) } ?: return null
        return ChartViewport.Saver.restore(salvo)
    }

    @Test
    fun `comeca vazio enquanto o usuario nao mexe no grafico`() {
        assertNull(ChartViewport().range)
    }

    @Test
    fun `guarda a faixa informada pela pagina`() {
        val viewport = ChartViewport()

        viewport.update(12.5, 40.0)

        assertArrayEquals(doubleArrayOf(12.5, 40.0), viewport.range, 0.0)
    }

    @Test
    fun `faixa invalida nao substitui a ultima valida`() {
        val viewport = ChartViewport()
        viewport.update(10.0, 30.0)

        viewport.update(30.0, 10.0)
        viewport.update(20.0, 20.0)
        viewport.update(Double.NaN, 30.0)
        viewport.update(0.0, Double.POSITIVE_INFINITY)

        assertArrayEquals(doubleArrayOf(10.0, 30.0), viewport.range, 0.0)
    }

    @Test
    fun `sem faixa nao ha o que salvar`() {
        assertNull(salvaERestaura(ChartViewport()))
    }

    @Test
    fun `a faixa salva volta igual depois da recriacao`() {
        val viewport = ChartViewport().apply { update(-3.0, 57.25) }

        val restaurado = salvaERestaura(viewport)

        assertArrayEquals(doubleArrayOf(-3.0, 57.25), restaurado?.range, 0.0)
    }

    @Test
    fun `estado salvo com formato errado volta vazio`() {
        assertNull(ChartViewport.Saver.restore(doubleArrayOf(1.0))?.range)
        assertNull(ChartViewport.Saver.restore(doubleArrayOf(5.0, 1.0))?.range)
    }
}
