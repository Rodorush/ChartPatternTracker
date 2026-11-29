package br.com.rodorush.chartpatterntracker.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Decide se a série em cache ainda vale, para o app não chamar a `updateCandlesticks` à toa
 * nem seguir, depois do fechamento, com a vela que leu pela metade.
 *
 * A série lida da Brapi antes do último fechamento ([B3Calendar.lastSettlement]) nunca vale. A
 * Brapi devolve a vela do período em andamento, e a leitura feita com o pregão aberto traz a
 * última vela parcial. Depois do fechamento, a série é buscada mais uma vez, também no `1wk` e
 * no `1mo`, cuja vela em formação muda a cada pregão.
 *
 * Durante o pregão ([B3Calendar.currentSessionStart]), a série lida nele vale até completar o
 * intervalo de releitura, traga ela a vela do dia ou não: a duração da vela no intradiário, com
 * mínimo de 15 min, e 15 min no `1d`, no `1wk` e no `1mo`. Sem esse intervalo, o par cuja
 * leitura não trouxe a vela do dia chamaria a função em toda busca, e cada chamada desconta 1 da
 * cota diária: a Brapi publica a vela diária cerca de 1h10 depois da abertura, e o ativo sem
 * negócio não ganha vela. Passado o intervalo, o intradiário é lido de novo, para ganhar as
 * velas novas do dia. O intervalo conta do carimbo da função, que é a hora do servidor, até o
 * relógio do aparelho, e supõe os dois acertados, como ficam com a data e hora automáticas. Com
 * o relógio adiantado além do intervalo, o par voltaria a ser lido em toda busca.
 *
 * No mais, a série vale enquanto nenhum pregão da B3 abriu depois do período da última vela:
 * a semana no `1wk`, o mês no `1mo` e o dia nos demais, intradiários inclusive, fora do pregão.
 * Fim de semana, feriado e a madrugada antes da abertura não contam, e a vela do último pregão
 * basta. Durante o pregão, a vela em formação do `1d`, do `1wk` e do `1mo` vale como foi lida.
 */
internal object CandleFreshness {

    private const val MIN_REREAD_MS = 15 * 60_000L
    private const val DAY_MS = 24 * 60 * 60_000L

    /**
     * @param latestCandleTime início da última vela da série, em ms epoch (a Brapi carimba a
     * vela diária às 00:00 de Brasília e a semanal e a mensal no 1º pregão do período).
     * @param fetchedAt instante em que a série foi lida da Brapi, em ms epoch. `0` quando não
     * se sabe, o que dá a série como desatualizada.
     * @param now instante atual, em ms epoch.
     * @param timeframe intervalo no formato da Brapi, como em [TimeframeItem.value].
     */
    fun isUpToDate(latestCandleTime: Long, fetchedAt: Long, now: Long, timeframe: String): Boolean {
        val nowInstant = Instant.ofEpochMilli(now)
        if (fetchedAt < B3Calendar.lastSettlement(nowInstant).toEpochMilli()) return false
        val intradayDuration = intradayDuration(timeframe)
        val sessionStart = B3Calendar.currentSessionStart(nowInstant)?.toEpochMilli()
        if (sessionStart != null) {
            val rereadInterval = maxOf(intradayDuration ?: 0L, MIN_REREAD_MS)
            if (fetchedAt >= sessionStart && now - fetchedAt < rereadInterval) return true
            if (intradayDuration != null) return false
        }
        val candleDay = Instant.ofEpochMilli(latestCandleTime).atZone(B3Calendar.ZONE).toLocalDate()
        val lastSession = B3Calendar.lastOpenedSession(nowInstant)
        return !periodStart(candleDay, timeframe).isBefore(periodStart(lastSession, timeframe))
    }

    /** Duração da vela de [timeframe] quando é menor que um dia; `null` no 1d, 1wk, 1mo e no desconhecido. */
    private fun intradayDuration(timeframe: String): Long? =
        TimeframeItem.fromValue(timeframe)?.durationMillis?.takeIf { it < DAY_MS }

    private fun periodStart(day: LocalDate, timeframe: String): LocalDate = when (timeframe) {
        "1wk" -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        "1mo" -> day.withDayOfMonth(1)
        else -> day
    }
}
