package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/**
 * A vela do fim da série que ainda pode mudar sai da detecção. As datas usam o calendário da B3
 * de dezembro de 2026: 24, 25 e 31/12 não têm pregão.
 */
class ClosedCandlesTest {

    private fun brt(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, B3Calendar.ZONE).toInstant().toEpochMilli()

    private fun candle(time: Long, volume: Long? = 1_000) = Candlestick(time, 10f, 11f, 9f, 10.5f, volume)

    /** Vela com a assinatura da transitória da Brapi: os quatro preços iguais e volume 0. */
    private fun transitory(time: Long, volume: Long? = 0) = Candlestick(time, 10.5f, 10.5f, 10.5f, 10.5f, volume)

    private fun times(candles: List<Candlestick>) = candles.map { it.time }

    // Quinta 10/12 e sexta 11/12/2026, dois pregões comuns.
    private val daily = listOf(candle(brt(2026, 12, 10)), candle(brt(2026, 12, 11)))

    @Test
    fun `antes da abertura a vela do pregao anterior ja fechou`() {
        val untilYesterday = daily.dropLast(1)
        assertEquals(times(untilYesterday), times(closedCandles(untilYesterday, "1d", brt(2026, 12, 11, 9, 30))))
    }

    @Test
    fun `vela diaria do dia sai durante o pregao e volta as 19h`() {
        assertEquals(times(daily.dropLast(1)), times(closedCandles(daily, "1d", brt(2026, 12, 11, 11, 20))))
        assertEquals(times(daily.dropLast(1)), times(closedCandles(daily, "1d", brt(2026, 12, 11, 18, 59))))
        assertEquals(times(daily), times(closedCandles(daily, "1d", brt(2026, 12, 11, 19, 0))))
    }

    @Test
    fun `vela diaria de quatro precos iguais nao e transitoria`() {
        val series = listOf(candle(brt(2026, 12, 10)), transitory(brt(2026, 12, 11)))
        assertEquals(times(series), times(closedCandles(series, "1d", brt(2026, 12, 12, 10, 0))))
    }

    @Test
    fun `vela semanal fica aberta ate o fechamento de sexta`() {
        // A Brapi carimba a semanal no 1º pregão da semana: segunda 07/12/2026.
        val weekly = listOf(candle(brt(2026, 11, 30)), candle(brt(2026, 12, 7)))
        assertEquals(times(weekly.dropLast(1)), times(closedCandles(weekly, "1wk", brt(2026, 12, 7, 20, 0))))
        assertEquals(times(weekly.dropLast(1)), times(closedCandles(weekly, "1wk", brt(2026, 12, 10, 22, 0))))
        assertEquals(times(weekly.dropLast(1)), times(closedCandles(weekly, "1wk", brt(2026, 12, 11, 18, 59))))
        assertEquals(times(weekly), times(closedCandles(weekly, "1wk", brt(2026, 12, 11, 19, 0))))
        assertEquals(times(weekly), times(closedCandles(weekly, "1wk", brt(2026, 12, 13, 12, 0))))
    }

    @Test
    fun `semana sem pregao na quinta e na sexta fecha na quarta`() {
        val weekly = listOf(candle(brt(2026, 12, 14)), candle(brt(2026, 12, 21)))
        assertEquals(times(weekly.dropLast(1)), times(closedCandles(weekly, "1wk", brt(2026, 12, 23, 18, 59))))
        assertEquals(times(weekly), times(closedCandles(weekly, "1wk", brt(2026, 12, 23, 19, 0))))
    }

    @Test
    fun `vela mensal fecha no ultimo pregao do mes`() {
        // 31/12/2026 é quinta e não tem pregão: o último de dezembro é a quarta 30/12.
        val monthly = listOf(candle(brt(2026, 11, 3)), candle(brt(2026, 12, 1)))
        assertEquals(times(monthly.dropLast(1)), times(closedCandles(monthly, "1mo", brt(2026, 12, 15, 12, 0))))
        assertEquals(times(monthly.dropLast(1)), times(closedCandles(monthly, "1mo", brt(2026, 12, 30, 18, 59))))
        assertEquals(times(monthly), times(closedCandles(monthly, "1mo", brt(2026, 12, 30, 19, 0))))
    }

    @Test
    fun `vela horaria em formacao sai e a anterior fica`() {
        val hourly = listOf(candle(brt(2026, 12, 11, 10, 0)), candle(brt(2026, 12, 11, 11, 0)))
        assertEquals(listOf(brt(2026, 12, 11, 10, 0)), times(closedCandles(hourly, "1h", brt(2026, 12, 11, 11, 30))))
    }

    @Test
    fun `vela horaria lida pela metade segue fora depois da hora ate chegar a seguinte`() {
        // Lida às 10:05 com 5 min de negócio; às 11:02 o Room ainda vale pelo intervalo de releitura.
        val readAt1005 = listOf(candle(brt(2026, 12, 10, 16, 0)), candle(brt(2026, 12, 11, 10, 0)))
        assertEquals(listOf(brt(2026, 12, 10, 16, 0)), times(closedCandles(readAt1005, "1h", brt(2026, 12, 11, 11, 2))))
    }

    @Test
    fun `ultima vela horaria do dia espera o fechamento das 19h`() {
        val hourly = listOf(candle(brt(2026, 12, 11, 15, 0)), candle(brt(2026, 12, 11, 16, 0)))
        assertEquals(listOf(brt(2026, 12, 11, 15, 0)), times(closedCandles(hourly, "1h", brt(2026, 12, 11, 17, 20))))
        assertEquals(listOf(brt(2026, 12, 11, 15, 0)), times(closedCandles(hourly, "1h", brt(2026, 12, 11, 18, 59))))
        assertEquals(times(hourly), times(closedCandles(hourly, "1h", brt(2026, 12, 11, 19, 0))))
    }

    @Test
    fun `transitoria do pregao sai junto com a vela em formacao`() {
        val series = listOf(
            candle(brt(2026, 12, 11, 11, 0)),
            candle(brt(2026, 12, 11, 12, 0)),
            transitory(brt(2026, 12, 11, 12, 35))
        )
        val closed = closedCandles(series, "1h", brt(2026, 12, 11, 12, 36))
        assertEquals(listOf(brt(2026, 12, 11, 11, 0)), times(closed))
    }

    @Test
    fun `transitoria das 17h sai depois do fechamento e na manha seguinte`() {
        val series = listOf(
            candle(brt(2026, 12, 10, 15, 0)),
            candle(brt(2026, 12, 10, 16, 0)),
            transitory(brt(2026, 12, 10, 17, 0))
        )
        val expected = times(series.dropLast(1))
        assertEquals(expected, times(closedCandles(series, "1h", brt(2026, 12, 10, 22, 0))))
        assertEquals(expected, times(closedCandles(series, "1h", brt(2026, 12, 11, 9, 0))))
        assertEquals(expected, times(closedCandles(series, "15m", brt(2026, 12, 11, 9, 0))))
    }

    @Test
    fun `transitoria sem volume informado tambem sai`() {
        val series = listOf(candle(brt(2026, 12, 10, 16, 0)), transitory(brt(2026, 12, 10, 17, 0), volume = null))
        assertEquals(listOf(brt(2026, 12, 10, 16, 0)), times(closedCandles(series, "1h", brt(2026, 12, 10, 22, 0))))
    }

    @Test
    fun `vela de quatro precos iguais com negocio fica`() {
        val series = listOf(candle(brt(2026, 12, 10, 15, 0)), transitory(brt(2026, 12, 10, 16, 0), volume = 300))
        assertEquals(times(series), times(closedCandles(series, "1h", brt(2026, 12, 10, 22, 0))))
    }

    @Test
    fun `so a ultima vela pode ser transitoria`() {
        val series = listOf(
            candle(brt(2026, 12, 10, 14, 0)),
            transitory(brt(2026, 12, 10, 15, 0)),
            candle(brt(2026, 12, 10, 16, 0))
        )
        assertEquals(times(series), times(closedCandles(series, "1h", brt(2026, 12, 10, 22, 0))))
    }

    @Test
    fun `tempo fora da lista volta inteiro`() {
        assertEquals(times(daily), times(closedCandles(daily, "4h", brt(2026, 12, 11, 11, 20))))
    }

    @Test
    fun `serie vazia volta vazia`() {
        assertTrue(closedCandles(emptyList(), "1d", brt(2026, 12, 11, 11, 20)).isEmpty())
        assertTrue(closedCandles(emptyList(), "1h", brt(2026, 12, 11, 11, 20)).isEmpty())
    }
}
