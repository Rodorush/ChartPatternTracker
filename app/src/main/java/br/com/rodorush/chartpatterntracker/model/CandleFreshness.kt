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
 * Brapi devolve a vela do período em andamento, e a leitura feita com o pregão aberto a traz
 * parcial: a última no `1d`, no `1wk` e no `1mo` e, no intradiário, a penúltima, antes da vela
 * transitória que a Brapi põe no fim da série. Depois do fechamento, a série é buscada mais uma
 * vez, também no `1wk` e no `1mo`, cuja vela em formação muda a cada pregão.
 *
 * Durante o pregão ([B3Calendar.currentSessionStart]), a série lida nele vale até completar o
 * intervalo de releitura, traga ela a vela do dia ou não: a duração da vela no intradiário, com
 * mínimo de 15 min, e 15 min no `1d`, no `1wk` e no `1mo`. Sem esse intervalo, o par cuja
 * leitura não trouxe a vela do dia chamaria a função em toda busca, e cada chamada desconta 1 da
 * cota diária: a Brapi publica a vela diária cerca de 1h10 depois da abertura, e o ativo sem
 * negócio não ganha vela. Passado o intervalo, o intradiário é lido de novo, para ganhar as
 * velas novas do dia. O intervalo conta do carimbo da função, que é a hora do servidor, até o
 * relógio do aparelho. Com os dois desencontrados, o carimbo à frente do aparelho não conta, e o
 * aparelho adiantado vê o intervalo vencer antes; nos dois casos, quem segura o par enquanto o app
 * está aberto é o [RecentCalls], que conta só no relógio do aparelho.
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
        if (isWithinReread(fetchedAt, now, timeframe)) return true
        if (intradayDuration(timeframe) != null && B3Calendar.currentSessionStart(nowInstant) != null) return false
        val candleDay = Instant.ofEpochMilli(latestCandleTime).atZone(B3Calendar.ZONE).toLocalDate()
        val lastSession = B3Calendar.lastOpenedSession(nowInstant)
        return !periodStart(candleDay, timeframe).isBefore(periodStart(lastSession, timeframe))
    }

    /**
     * Se a leitura feita em [readAt] ainda segura a série em [now] pelo intervalo de releitura:
     * durante o pregão, feita nele há menos que o intervalo do [timeframe]. Fora do pregão, e com
     * [readAt] depois de [now], `false`.
     *
     * @param readAt instante da leitura, em ms epoch.
     * @param now instante atual, em ms epoch.
     */
    fun isWithinReread(readAt: Long, now: Long, timeframe: String): Boolean {
        val sessionStart = B3Calendar.currentSessionStart(Instant.ofEpochMilli(now))?.toEpochMilli() ?: return false
        val rereadInterval = maxOf(intradayDuration(timeframe) ?: 0L, MIN_REREAD_MS)
        return readAt >= sessionStart && now - readAt in 0L until rereadInterval
    }

    /** Duração da vela de [timeframe] quando é menor que um dia; `null` no 1d, 1wk, 1mo e no desconhecido. */
    private fun intradayDuration(timeframe: String): Long? =
        TimeframeItem.fromValue(timeframe)?.durationMillis?.takeIf { it < DAY_MS }
}

/**
 * Primeiro dia do período da vela que cai em [day]: a segunda-feira da semana no `1wk`, o dia 1
 * no `1mo` e o próprio dia nos demais.
 *
 * @param timeframe intervalo no formato da Brapi, como em [TimeframeItem.value].
 */
internal fun periodStart(day: LocalDate, timeframe: String): LocalDate = when (timeframe) {
    "1wk" -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    "1mo" -> day.withDayOfMonth(1)
    else -> day
}
