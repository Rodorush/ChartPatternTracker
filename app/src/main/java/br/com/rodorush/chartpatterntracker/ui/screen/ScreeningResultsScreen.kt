package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.model.ScreeningPair
import br.com.rodorush.chartpatterntracker.ui.theme.ChartPatternTrackerTheme
import br.com.rodorush.chartpatterntracker.viewmodel.ScreeningViewModel
import br.com.rodorush.customlogs.Log
import coil.compose.AsyncImage
import coil.request.ImageRequest

private const val TAG = "ScreeningResultsScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreeningResultsScreen(
    viewModel: ScreeningViewModel = viewModel(),
    onNavigateBack: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onCardClick: (String, String, String) -> Unit = { _, _, _ -> },
    onNavigateToProfile: () -> Unit = {}
) {
    Log.d(TAG, "Tela ScreeningResultsScreen carregada")
    val screeningResults by viewModel.screeningResults.collectAsState()
    val patternImageUrls by viewModel.patternImageUrls.collectAsState()
    val screeningFailures by viewModel.screeningFailures.collectAsState()
    val dismissedFailures by viewModel.dismissedFailures.collectAsState()
    val stalePairs by viewModel.stalePairs.collectAsState()
    val dismissedStale by viewModel.dismissedStale.collectAsState()
    val emptyPairs by viewModel.emptyPairs.collectAsState()
    val dismissedEmpty by viewModel.dismissedEmpty.collectAsState()
    val isScreening by viewModel.isScreening.collectAsState()
    val shouldRefresh by viewModel.shouldRefresh.collectAsState()

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.startScreening()
        }
    }

    var searchText by remember { mutableStateOf("") }

    BackHandler(enabled = true) {
        viewModel.cancelScreening()
        onNavigateBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onNavigateToProfile) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.profile)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.search_patterns_found)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.search)
                                )
                            }
                        )
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        viewModel.cancelScreening()
                        onNavigateBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        viewModel.cancelScreening()
                        onNavigateHome()
                    }) {
                        Icon(
                            Icons.Default.Home,
                            contentDescription = stringResource(R.string.home),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.retryScreening() },
                        enabled = !isScreening
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.retry_screening),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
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
                text = stringResource(R.string.patterns_found_completed),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (screeningFailures.any { it !in dismissedFailures }) {
                PairsNotice(
                    title = stringResource(R.string.screening_failures),
                    pairs = screeningFailures,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    dismissLabel = stringResource(R.string.dismiss_screening_failures),
                    onDismiss = { viewModel.dismissFailures() }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (emptyPairs.any { it !in dismissedEmpty }) {
                PairsNotice(
                    title = stringResource(R.string.screening_no_candles),
                    pairs = emptyPairs,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    dismissLabel = stringResource(R.string.dismiss_screening_no_candles),
                    onDismiss = { viewModel.dismissEmpty() }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (stalePairs.any { it !in dismissedStale }) {
                PairsNotice(
                    title = stringResource(R.string.screening_stale),
                    pairs = stalePairs,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    dismissLabel = stringResource(R.string.dismiss_screening_stale),
                    onDismiss = { viewModel.dismissStale() }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (screeningResults.isEmpty()) {
                if (isScreening) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else {
                    Text(
                        text = stringResource(id = R.string.no_patterns_found),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            } else {
                val filteredResults = screeningResults.filter { result ->
                    val q = searchText.trim()
                    if (q.isEmpty()) true else {
                        result.asset.ticker.contains(q, ignoreCase = true) ||
                        result.asset.displayName.contains(q, ignoreCase = true) ||
                        result.pattern.getLocalized("name").contains(q, ignoreCase = true)
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filteredResults) { result ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCardClick(result.asset.ticker, result.timeframe.value, result.pattern.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(patternImageUrls[result.pattern.id])
                                        .crossfade(true)
                                        .build(),
                                    placeholder = painterResource(id = R.drawable.castical_64px),
                                    // URL ainda não resolvida, ou imagem que não baixou: o ícone
                                    // fica no lugar.
                                    fallback = painterResource(id = R.drawable.castical_64px),
                                    error = painterResource(id = R.drawable.castical_64px),
                                    contentDescription = stringResource(R.string.pattern_description),
                                    modifier = Modifier.size(60.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 8.dp)
                                ) {
                                    Text(
                                        text = stringResource(result.timeframe.nameRes),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = result.asset.ticker,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val assetName = result.asset.displayName
                                    if (assetName.isNotEmpty()) {
                                        Text(
                                            text = assetName,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = result.pattern.getLocalized("name"),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "Confiabilidade: ${result.reliability}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Image(
                                        painter = painterResource(id = result.indicationIcon),
                                        contentDescription = result.indication,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Text(
                                        text = result.indication,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
                if (isScreening) {
                    Spacer(modifier = Modifier.height(16.dp))
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                Text(
                    text = stringResource(R.string.total_results_found, filteredResults.size),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 8.dp)
                )
            }
        }
    }
}

/** Aviso que lista pares da varredura agrupados por tempo gráfico, com botão de fechar. */
@Composable
private fun PairsNotice(
    title: String,
    pairs: List<ScreeningPair>,
    containerColor: Color,
    contentColor: Color,
    dismissLabel: String,
    onDismiss: () -> Unit
) {
    val tickersByTimeframe = pairs.groupBy({ it.timeframe }, { it.ticker })
    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                tickersByTimeframe.forEach { (timeframe, tickers) ->
                    Text(
                        text = "${stringResource(timeframe.nameRes)}: ${tickers.joinToString(", ")}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = dismissLabel,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ScreeningResultsScreenPreview() {
    ChartPatternTrackerTheme {
        ScreeningResultsScreen(
            onNavigateHome = {},
            onCardClick = { _, _, _ -> }
        )
    }
}
