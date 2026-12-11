package br.com.rodorush.chartpatterntracker.api

import com.google.gson.annotations.SerializedName

/**
 * Item do `historicalDataPrice` da Brapi, com `date` em segundos.
 *
 * Os campos são anuláveis porque a Brapi manda alguns deles `null`, como o `open` de todos os
 * itens do `1d` e do `1wk` de alguns ETFs de renda fixa. Num campo não nulo, o Gson deixaria o
 * valor padrão, `0.0`, e o item viraria uma vela com abertura zero.
 */
data class HistoricalData(
    @SerializedName("date") val date: Long?,
    @SerializedName("open") val open: Double?,
    @SerializedName("high") val high: Double?,
    @SerializedName("low") val low: Double?,
    @SerializedName("close") val close: Double?,
    @SerializedName("volume") val volume: Long?
)
