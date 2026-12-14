package br.com.rodorush.chartpatterntracker.api

/**
 * Lista de ativos como a `listAssets` a devolve e como o `AssetListCache` a grava em JSON. O
 * arquivo salvo guarda os nomes dos campos, que o `proguard-rules.pro` mantém para todo o pacote
 * `api`: renomear um campo deixa ilegível a lista que uma versão anterior gravou.
 *
 * Anuláveis porque o Gson ignora a nulidade do Kotlin: o campo ausente chega como null.
 */
data class QuoteListResponse(
    val stocks: List<StockQuote>?
)

/** Ativo da lista, com os campos do `/quote/list` da Brapi que o app usa. */
data class StockQuote(
    val stock: String,
    val name: String,
    val close: Double?,
    val change: Double?,
    val logo: String?
)
