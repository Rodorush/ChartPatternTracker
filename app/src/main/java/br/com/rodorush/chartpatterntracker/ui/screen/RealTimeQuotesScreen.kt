package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.model.AssetItem
import br.com.rodorush.chartpatterntracker.ui.component.SearchField
import br.com.rodorush.chartpatterntracker.util.LocalAssetsProvider
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/** Moeda de todo ativo listado: as cotações vêm da B3. */
private val BRL: Currency = Currency.getInstance("BRL")

/** Largura da coluna de preço: cabe `R$ 163.401,00` na fonte padrão. */
private val PRICE_COLUMN_WIDTH = 104.dp

/**
 * Preço em reais no formato do [locale]: o valor é sempre em real, e o idioma só decide a
 * posição do símbolo e os separadores, como `R$ 12,34` em pt-BR, `R$12.34` em en-US e
 * `12,34 R$` em es-ES. O símbolo é sempre `R$`, porque o padrão do espanhol escreveria `BRL`.
 * O espaço entre símbolo e número é o comum, e não o não separável do formatador: na coluna
 * estreita, com fonte grande, a linha quebra ali, e não no meio do número.
 */
internal fun formatBrl(price: Double, locale: Locale): String {
    val format = NumberFormat.getCurrencyInstance(locale).apply { currency = BRL }
    (format as? DecimalFormat)?.let {
        it.decimalFormatSymbols = it.decimalFormatSymbols.apply { currencySymbol = "R$" }
    }
    return format.format(price).replace('\u00A0', ' ').replace('\u202F', ' ')
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealTimeQuotesScreen(
    onNavigateBack: () -> Unit = {},
    onRowClick: (String) -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val assetsProvider = LocalAssetsProvider.current
    var assets by remember { mutableStateOf<List<AssetItem>>(emptyList()) }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!isLoaded) {
            assetsProvider.fetchAssets { loadedAssets ->
                val filtered = loadedAssets.filterNot { it.ticker.endsWith("F", ignoreCase = true) }
                assets = filtered.sortedBy { it.ticker }
                isLoaded = true
            }
        }
    }

    var searchText by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                        IconButton(onClick = onNavigateToProfile) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.profile)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        SearchField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            placeholder = stringResource(R.string.search_assets),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.real_time_quotes),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(40.dp))
                Text(text = stringResource(R.string.ticker), modifier = Modifier.weight(1f))
                Text(text = stringResource(R.string.last_price), modifier = Modifier.width(PRICE_COLUMN_WIDTH))
                Text(text = stringResource(R.string.change_percent), modifier = Modifier.width(80.dp))
                Spacer(modifier = Modifier.width(40.dp))
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                val query = searchText.trim()
                val filtered = assets.filter { it.ticker.contains(query, ignoreCase = true) }
                items(filtered) { asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(asset.ticker) }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(asset.logo)
                                .decoderFactory(SvgDecoder.Factory())
                                .build(),
                            contentDescription = stringResource(R.string.logo),
                            modifier = Modifier.width(40.dp)
                        )
                        Text(
                            text = asset.ticker,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatBrl(asset.lastPrice, locale),
                            modifier = Modifier.width(PRICE_COLUMN_WIDTH)
                        )
                        val changeColor = if (asset.changePercent >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        Text(
                            text = (if (asset.changePercent >= 0) "+" else "") + "%.2f%%".format(asset.changePercent),
                            color = changeColor,
                            modifier = Modifier.width(80.dp)
                        )
                    }
                }
            }
        }
    }
}
