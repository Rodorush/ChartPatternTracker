package br.com.rodorush.chartpatterntracker.model

import androidx.annotation.StringRes
import br.com.rodorush.chartpatterntracker.R

/**
 * Tempo gráfico oferecido na varredura.
 *
 * @param value intervalo no formato do parâmetro `interval` da Brapi. Também nomeia a
 * subcoleção de velas no Firestore e a série no cache local.
 * @param durationMillis duração de uma vela, em ms. O gráfico a soma ao início da última vela
 * de uma ocorrência para fechar o destaque do padrão. No `1mo` vale 30 dias, aproximação de um
 * mês de 28 a 31.
 */
data class TimeframeItem(
    @StringRes val nameRes: Int,
    val value: String,
    val durationMillis: Long
) {
    companion object {
        private const val MINUTE_MS = 60_000L
        private const val HOUR_MS = 60 * MINUTE_MS
        private const val DAY_MS = 24 * HOUR_MS

        /**
         * Só entram intervalos que a Brapi conhece: qualquer outro valor ela recusa com 400.
         * Quais deles respondem depende do plano do token.
         */
        val availableTimeframes = listOf(
            TimeframeItem(R.string.timeframe_1m, "1m", MINUTE_MS),
            TimeframeItem(R.string.timeframe_2m, "2m", 2 * MINUTE_MS),
            TimeframeItem(R.string.timeframe_5m, "5m", 5 * MINUTE_MS),
            TimeframeItem(R.string.timeframe_15m, "15m", 15 * MINUTE_MS),
            TimeframeItem(R.string.timeframe_30m, "30m", 30 * MINUTE_MS),
            TimeframeItem(R.string.timeframe_1h, "1h", HOUR_MS),
            TimeframeItem(R.string.timeframe_1d, "1d", DAY_MS),
            TimeframeItem(R.string.timeframe_1w, "1wk", 7 * DAY_MS),
            TimeframeItem(R.string.timeframe_1mo, "1mo", 30 * DAY_MS)
        )

        /** Item de [availableTimeframes] com este [value], ou `null` quando a lista não o tem. */
        fun fromValue(value: String): TimeframeItem? = availableTimeframes.firstOrNull { it.value == value }
    }
}
