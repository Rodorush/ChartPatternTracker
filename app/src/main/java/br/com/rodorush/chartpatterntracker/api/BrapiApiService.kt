package br.com.rodorush.chartpatterntracker.api

import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface BrapiApiService {
    /**
     * Uma página da lista de ativos. A Brapi só devolve `hasNextPage` quando a chamada traz
     * [limit], e corta a página em 2.000 itens mesmo com um [limit] maior.
     *
     * @param sortBy `name`, `close`, `change`, `change_abs`, `volume` ou `market_cap_basic`; outro
     * valor volta 400.
     * @param page começa em 1.
     */
    @GET("api/quote/list")
    suspend fun getQuoteList(
        @Header("Authorization") authorization: String,
        @Query("sortBy") sortBy: String,
        @Query("sortOrder") sortOrder: String,
        @Query("limit") limit: Int,
        @Query("page") page: Int
    ): QuoteListResponse

    @GET("api/quote/{ticker}")
    suspend fun getHistoricalData(
        @Path("ticker") ticker: String,
        @Query("range") range: String = "3mo", // Adicionando range como opcional
        @Query("interval") interval: String,
        @Query("token") token: String
    ): BrapiResponse

    /** Anuláveis porque o Gson ignora a nulidade do Kotlin: o campo ausente chega como null. */
    data class QuoteListResponse(
        val stocks: List<StockQuote>?,
        val hasNextPage: Boolean? = null,
        val totalCount: Int? = null
    )

    data class StockQuote(
        val stock: String,
        val name: String,
        val close: Double?,
        val change: Double?,
        val logo: String?
    )
}
