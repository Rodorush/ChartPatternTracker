package br.com.rodorush.chartpatterntracker.model

/**
 * Velas lidas da resposta da `updateCandlesticks`.
 *
 * @property discarded quantos itens da resposta ficaram de fora por não serem vela válida.
 */
internal data class UpdateCandlesticksResponse(
    val remote: RemoteCandlesticks,
    val discarded: Int
)

/**
 * Lê o `data` da resposta da `updateCandlesticks`.
 *
 * Só a lista vazia vira série vazia: é a resposta para o ativo sem negócios no período e para o
 * par cujos itens a Brapi manda sem preço, que a função descarta. O [EmptyPairs] a guarda até o
 * próximo fechamento. A resposta que não é lista, ou que tem itens mas nenhuma vela válida, é
 * falha, para não ser guardada como par sem velas e para a busca seguir para a Brapi direta.
 *
 * @param calledAt instante da chamada, em ms epoch. Vira o carimbo da leitura quando a
 * resposta não traz `fetchedAt`, como na lista vazia.
 * @throws IllegalStateException quando a resposta não é lista ou não tem nenhuma vela válida.
 */
internal fun parseUpdateCandlesticksResponse(data: Any?, calledAt: Long): UpdateCandlesticksResponse {
    val raw = data as? List<*>
        ?: throw IllegalStateException("Resposta da updateCandlesticks sem lista de velas")
    val items = raw.map { it as? Map<*, *> }
    val candles = items.mapNotNull { it?.toCandlestick() }
    if (raw.isNotEmpty() && candles.isEmpty()) {
        throw IllegalStateException("Resposta da updateCandlesticks sem vela válida entre ${raw.size} itens")
    }
    // O carimbo é o do servidor, o mesmo que a função grava no Firestore: assim o Room e o
    // Firestore medem a leitura pelo mesmo relógio.
    val fetchedAt = items.firstNotNullOfOrNull { (it?.get("fetchedAt") as? Number)?.toLong() } ?: calledAt
    return UpdateCandlesticksResponse(
        RemoteCandlesticks(candles, fetchedAt, complete = candles.size == raw.size),
        raw.size - candles.size
    )
}

/** Vela do item da resposta, ou `null` quando falta o horário ou um dos preços. */
private fun Map<*, *>.toCandlestick(): Candlestick? {
    return Candlestick(
        time = (this["time"] as? Number)?.toLong() ?: return null,
        open = (this["open"] as? Number)?.toFloat() ?: return null,
        high = (this["high"] as? Number)?.toFloat() ?: return null,
        low = (this["low"] as? Number)?.toFloat() ?: return null,
        close = (this["close"] as? Number)?.toFloat() ?: return null,
        volume = (this["volume"] as? Number)?.toLong()
    )
}
