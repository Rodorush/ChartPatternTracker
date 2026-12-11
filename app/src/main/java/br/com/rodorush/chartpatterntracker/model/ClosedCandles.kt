package br.com.rodorush.chartpatterntracker.model

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private const val DAY_MS = 24 * 60 * 60_000L

/**
 * A série sem as velas do fim que ainda podem mudar, para a detecção só achar padrão em vela
 * fechada. Achado em vela aberta sumiria sem aviso na releitura, quando a vela fechada a
 * substitui. O gráfico segue mostrando a série inteira.
 *
 * Saem só velas do fim da série:
 * - No intradiário, a vela transitória que a Brapi põe no fim de todo intradiário no range de
 *   3 meses, com o horário da última cotação, os quatro preços iguais e volume 0 (medido em
 *   08/12/2026 com VALE3 e PETR4). Para os detectores ela é um Doji perfeito, e a das 17:00 fica
 *   na série até o pregão seguinte. Depois dela, sai a última vela real enquanto o pregão dela
 *   não fechou ([B3Calendar.settlementOf], 19:00). Durante o pregão, ela é a vela em formação ou
 *   a que foi lida antes de a seguinte existir. A série lida com o pregão aberto vale no Room
 *   pelo intervalo de releitura ([CandleFreshness.isWithinReread]), e a vela lida pela metade
 *   seguiria parcial depois de vencer o horário dela. A última do dia também espera as 19:00,
 *   como a diária, que a Brapi ainda muda depois do fim da negociação. A vela que já tinha a
 *   seguinte na leitura estava fechada quando foi lida. Também sai a vela cujo início mais a
 *   duração do [TimeframeItem] ainda não passou em [now].
 * - No `1d`, no `1wk` e no `1mo`, a vela cujo período (o dia, a semana ou o mês) ainda tem
 *   pregão que fecha depois de [now]: a do dia até as 19:00, a da semana até o fechamento do
 *   último pregão dela e a do mês até o do último pregão do mês. A série lida antes do fechamento
 *   já não vale no Room depois dele ([CandleFreshness.isUpToDate]) e é relida.
 *
 * A série vencida do Room pode trazer uma vela lida pela metade em outro dia, e ela conta como
 * fechada. A tela já avisa que essa série pode estar desatualizada. A regra conta no relógio do
 * aparelho: adiantado, ele solta a vela antes do fechamento.
 *
 * @param candles série em ordem crescente de horário.
 * @param timeframe intervalo no formato da Brapi, como em [TimeframeItem.value]. Fora de
 * [TimeframeItem.availableTimeframes], a série volta inteira.
 * @param now instante atual, em ms epoch.
 */
internal fun closedCandles(candles: List<Candlestick>, timeframe: String, now: Long): List<Candlestick> {
    val duration = TimeframeItem.fromValue(timeframe)?.durationMillis ?: return candles
    val nowInstant = Instant.ofEpochMilli(now)
    if (duration < DAY_MS) {
        val real = if (candles.lastOrNull()?.isTransitory() == true) candles.dropLast(1) else candles
        val last = real.lastOrNull() ?: return real
        val lastSettled = !B3Calendar.settlementOf(dayOf(last.time)).isAfter(nowInstant)
        val settled = if (lastSettled) real else real.dropLast(1)
        return settled.dropLastWhile { it.time + duration > now }
    }
    return candles.dropLastWhile { hasSessionToSettle(it.time, timeframe, nowInstant) }
}

private fun dayOf(time: Long): LocalDate = Instant.ofEpochMilli(time).atZone(B3Calendar.ZONE).toLocalDate()

/** Os quatro preços iguais e volume 0 ou ausente: a assinatura da vela transitória. */
private fun Candlestick.isTransitory(): Boolean =
    open == high && high == low && low == close && (volume ?: 0L) == 0L

/** Se o período da vela que começa em [candleTime] ainda tem pregão que fecha depois de [now]. */
private fun hasSessionToSettle(candleTime: Long, timeframe: String, now: Instant): Boolean {
    val start = periodStart(dayOf(candleTime), timeframe)
    val end = periodEnd(start, timeframe)
    return generateSequence(start) { it.plusDays(1) }
        .takeWhile { !it.isAfter(end) }
        .any { B3Calendar.isTradingDay(it) && B3Calendar.settlementOf(it).isAfter(now) }
}

/** Último dia do período que começa em [start], como em [periodStart]. */
private fun periodEnd(start: LocalDate, timeframe: String): LocalDate = when (timeframe) {
    "1wk" -> start.plusDays(6)
    "1mo" -> start.with(TemporalAdjusters.lastDayOfMonth())
    else -> start
}
