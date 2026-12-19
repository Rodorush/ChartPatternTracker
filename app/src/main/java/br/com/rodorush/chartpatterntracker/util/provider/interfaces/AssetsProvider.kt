package br.com.rodorush.chartpatterntracker.util.provider.interfaces

import br.com.rodorush.chartpatterntracker.model.AssetItem

interface AssetsProvider {
    /**
     * Carrega a lista de ativos e a entrega em [onResult], vazia quando não há nenhuma, com o
     * instante em que a fonte a leu da Brapi, em ms epoch. O instante é `null` quando não se sabe,
     * como na lista da última carga.
     *
     * @param useLastLoad `true` aceita, quando a fonte não responde, a lista da última carga,
     * cujos preços são os daquele momento. A tela de cotações, que mostra o preço com o horário
     * da leitura, fica no padrão `false`.
     */
    suspend fun fetchAssets(
        useLastLoad: Boolean = false,
        onResult: (assets: List<AssetItem>, fetchedAt: Long?) -> Unit
    )
}
