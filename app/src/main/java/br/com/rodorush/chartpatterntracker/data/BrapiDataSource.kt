package br.com.rodorush.chartpatterntracker.data

import br.com.rodorush.chartpatterntracker.BuildConfig
import br.com.rodorush.chartpatterntracker.api.BrapiApiService
import br.com.rodorush.chartpatterntracker.api.BrapiResponse
import br.com.rodorush.chartpatterntracker.api.HistoricalData
import br.com.rodorush.chartpatterntracker.model.Candlestick
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class BrapiDataSource : AssetDataSource {
    private var apiKey: String = BuildConfig.BRAPI_TOKEN
    private val service: BrapiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://brapi.dev/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BrapiApiService::class.java)
    }

    override suspend fun getHistoricalData(ticker: String, range: String, interval: String): Result<List<Candlestick>> {
        return try {
            service.getHistoricalData(ticker, range, interval, apiKey).toCandles()
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun requiresApiKey(): Boolean = true

    override fun setApiKey(apiKey: String) {
        this.apiKey = apiKey
    }
}

/**
 * Velas da resposta da cotação da Brapi, com o horário em ms epoch.
 *
 * O item sem data válida ou sem um dos quatro preços não é vela e fica de fora, com a mesma
 * regra da `updateCandlesticks` (`isCandle`, em `functions/candles.js`). É o caso do `open: null`
 * que a Brapi manda em todos os itens do `1d` e do `1wk` de alguns ETFs de renda fixa: a série
 * sai vazia, como a resposta da função para o mesmo par.
 *
 * Também vale como série sem velas o `historicalDataPrice` presente e vazio, que é como a Brapi
 * responde para o ativo sem negócios no período. A resposta sem `results` ou sem o campo não diz
 * se há velas e vira falha: a varredura não pode avisá-la como série sem velas.
 */
internal fun BrapiResponse.toCandles(): Result<List<Candlestick>> {
    val history = results?.firstOrNull()?.historicalDataPrice
        ?: return Result.failure(IllegalStateException("Resposta da Brapi sem historicalDataPrice"))
    return Result.success(history.mapNotNull { it.toCandlestick() })
}

/** Vela do item, ou `null` quando falta a data ou um dos quatro preços. */
private fun HistoricalData.toCandlestick(): Candlestick? {
    val seconds = date?.takeIf { it > 0 } ?: return null
    return Candlestick(
        time = seconds * 1000L,
        open = open?.toFloat() ?: return null,
        high = high?.toFloat() ?: return null,
        low = low?.toFloat() ?: return null,
        close = close?.toFloat() ?: return null,
        volume = volume
    )
}
