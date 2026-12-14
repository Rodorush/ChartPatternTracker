package br.com.rodorush.chartpatterntracker.ui.screen

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.annotation.StringRes
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.chartpatterntracker.model.TimeframeItem
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.viewmodel.ChartError
import br.com.rodorush.chartpatterntracker.viewmodel.ChartViewModel
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import br.com.rodorush.chartpatterntracker.util.LocalPatternProvider
import br.com.rodorush.customlogs.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.koin.androidx.compose.koinViewModel

private const val TAG = "ChartDetailScreen"

/** Texto do aviso de cada [ChartError], no idioma do app. */
@StringRes
internal fun chartErrorMessage(error: ChartError): Int = when (error) {
    ChartError.NO_CANDLES -> R.string.chart_error_no_candles
    ChartError.NOT_IN_PLAN -> R.string.chart_error_not_in_plan
    ChartError.QUOTA_EXCEEDED -> R.string.chart_error_quota_exceeded
    ChartError.FETCH_FAILED -> R.string.chart_error_fetch_failed
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartDetailScreen(
    ticker: String,
    timeframe: String,
    patternId: String? = null,
    detectPatterns: Boolean = true,
    onNavigateBack: () -> Unit
) {
    val viewModel: ChartViewModel = koinViewModel() // Deixa o Koin fornecer o ViewModel

    val candlestickData by viewModel.candlestickData.collectAsState()
    val patternsData by viewModel.patternsData.collectAsState()
    val error by viewModel.error.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isStale by viewModel.isStale.collectAsState()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isChartInitialized by remember { mutableStateOf(false) }
    // Zoom e arrasto do usuário: o giro em tela grande recria a Activity e o WebView, e o gráfico
    // novo reabre no mesmo trecho.
    val viewport = rememberSaveable(saver = ChartViewport.Saver) { ChartViewport() }
    val coroutineScope = rememberCoroutineScope()
    val patternProvider = LocalPatternProvider.current
    var patternName by remember { mutableStateOf<String?>(null) }
    val timeframeItem = remember(timeframe) { TimeframeItem.fromValue(timeframe) }

    // Gerenciar o botão Back do Android
    BackHandler(enabled = true) {
        Log.d(TAG, "Android Back button pressed, calling onNavigateBack")
        onNavigateBack()
    }

    LaunchedEffect(ticker, timeframe, patternId, detectPatterns) {
        if (timeframeItem == null) {
            Log.e(
                TAG,
                "Tempo gráfico fora da lista: o destaque do padrão não é desenhado",
                IllegalArgumentException("timeframe desconhecido: $timeframe"),
                "timeframe" to timeframe
            )
        }
        val ids = if (detectPatterns) {
            patternId?.let { listOf(it) } ?: br.com.rodorush.chartpatterntracker.model.pattern.PatternDetectorRegistry.registeredIds()
        } else emptyList()
        viewModel.fetchData(ticker, "3mo", timeframe, detectPatterns, ids)
        patternName = null
        patternId?.let { id ->
            patternProvider.fetchPatternById(id) { pattern ->
                patternName = pattern?.getLocalized("name")
            }
        }
    }

    LaunchedEffect(candlestickData, patternsData, isChartInitialized) {
        if (candlestickData.isNotEmpty() && isChartInitialized) {
            webViewRef?.let { webView ->
                // Construir intervalos de destaque por ocorrência
                val occurrences = if (patternId != null) {
                    patternsData[patternId].orEmpty()
                } else {
                    patternsData.values.flatten()
                }
                // Sem a duração da vela, não há como fechar o destaque na largura certa.
                val step = timeframeItem?.durationMillis
                val highlightRanges = occurrences.mapNotNull { occ ->
                    val times = occ.candles.map { it.time }.sorted()
                    if (times.isEmpty() || step == null) null else {
                        val from = times.first()
                        val last = times.last()
                        val to = last + step
                        val minPrice = occ.candles.minOf { it.low.toDouble() }.toFloat()
                        val maxPrice = occ.candles.maxOf { it.high.toDouble() }.toFloat()
                        mapOf(
                            "type" to "REGULAR",
                            "from" to from,
                            "to" to to,
                            "min" to minPrice,
                            "max" to maxPrice,
                            "border" to mapOf("left" to true, "right" to true),
                            "label" to mapOf(
                                "text" to (patternName ?: patternId ?: "Pattern"),
                                "placement" to "right-right"
                            )
                        )
                    }
                }

                val jsonData = candlestickData.toChartPayload(highlightRanges, viewport.range)
                Log.d(TAG, "Updating chart with ${candlestickData.size} candles and ${highlightRanges.size} highlights")
                coroutineScope.launch {
                    delay(50)
                    webView.evaluateJavascript("updateChart('$jsonData')", null)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val timeframeName = timeframeItem?.let { stringResource(it.nameRes) }
                        ?: timeframe.uppercase()
                    Column {
                        Text(
                            text = stringResource(
                                R.string.chart_detail_title,
                                ticker.uppercase(),
                                timeframeName
                            ),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        patternName?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        Log.d(TAG, "UI Back button clicked")
                        onNavigateBack()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        content = { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                if (isStale) {
                    Text(
                        text = stringResource(R.string.chart_stale_data),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AndroidView(
                        modifier = Modifier.matchParentSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                // Assegura LayoutParams preenchendo o contêiner
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                val shortMonths = ctx.resources.getStringArray(R.array.chart_short_months).toList()
                                addJavascriptInterface(
                                    WebAppInterface(
                                        webView = this,
                                        shortMonths = shortMonths,
                                        onViewportChanged = viewport::update,
                                        onChartInitialized = { isChartInitialized = true }
                                    ),
                                    "AndroidInterface"
                                )
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val url = request.url.toString()
                                        Log.d(TAG, "WebView loading URL: $url")
                                        return !url.startsWith("file:///android_asset/")
                                    }

                                    override fun onPageFinished(view: WebView, url: String) {
                                        Log.d(TAG, "WebView page finished: $url")
                                        // Força a inicialização do gráfico caso o onload não dispare
                                        view.evaluateJavascript(
                                            (
                                                """
                                                (function(){
                                                    try {
                                                        console.log('[Android] onPageFinished: attempting initializeChart');
                                                        if (typeof initializeChart === 'function') {
                                                            initializeChart();
                                                        } else {
                                                            console.warn('[Android] initializeChart is not defined yet');
                                                        }
                                                        var el = document.getElementById('chart');
                                                        if (el) {
                                                            var r = el.getBoundingClientRect();
                                                            console.log('[Android] chart container size after finish:', r.width + 'x' + r.height);
                                                        }
                                                    } catch (e) {
                                                        console.error('[Android] initializeChart error:', e);
                                                    }
                                                })();
                                                """
                                                ).trimIndent(),
                                            null
                                        )
                                    }
                                }
                                loadUrl("file:///android_asset/chart.html")
                                Log.d(TAG, "WebView created and loading chart.html")
                            }
                        },
                        // O WebView sai da composição de vez ao voltar e no giro, com a Activity
                        // recriada. Sem o destroy, ele segue vivo, com a página e a ponte do
                        // JavaScript.
                        onRelease = { webView ->
                            Log.d(TAG, "Liberando o WebView do gráfico")
                            webView.stopLoading()
                            webView.removeJavascriptInterface("AndroidInterface")
                            webView.destroy()
                        },
                        update = { /* Evitar recarga */ }
                    )

                    // Depois do WebView: o que vem antes no Box fica atrás da página do gráfico.
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    error?.let {
                        Text(
                            text = stringResource(chartErrorMessage(it)),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        )
                    }
                }
            }
        }
    )
}

/**
 * Ponte entre o `chart.html` e o app, exposta à página como `AndroidInterface`.
 *
 * @param shortMonths nomes curtos dos 12 meses no idioma do app, que o eixo de datas do gráfico
 * usa; sem eles, a biblioteca escreve os meses em inglês.
 * @param onViewportChanged recebe o enquadramento horizontal (`xStart`, `xEnd`, em unidades de vela
 * da DXCharts) depois que o usuário mexe no gráfico. Chamado fora da thread principal.
 */
class WebAppInterface(
    private val webView: WebView,
    private val shortMonths: List<String>,
    private val onViewportChanged: (Double, Double) -> Unit,
    private val onChartInitialized: () -> Unit
) {
    private var isDestroyed by mutableStateOf(false)

    /** Os [shortMonths] em JSON, lidos pela página antes de criar o gráfico. */
    @JavascriptInterface
    fun shortMonths(): String = JSONArray(shortMonths).toString()

    /** Enquadramento que o usuário deu ao gráfico com zoom ou arrasto. */
    @JavascriptInterface
    fun viewportChanged(xStart: Double, xEnd: Double) = onViewportChanged(xStart, xEnd)

    @JavascriptInterface
    fun chartInitialized() {
        if (!isDestroyed) {
            Log.d(TAG, "JavaScript: chartInitialized called")
            onChartInitialized()
        } else {
            Log.w(TAG, "JavaScript: chartInitialized ignored, WebView destroyed")
        }
    }

    @JavascriptInterface
    fun updateChart(jsonData: String) {
        if (!isDestroyed) {
            Log.d(TAG, "JavaScript: updateChart called")
            webView.post {
                if (!isDestroyed) {
                    webView.evaluateJavascript(
                        """
                        (function() {
                            if (!chart) {
                                console.error('Chart not initialized. Initializing now...');
                                initializeChart();
                            }
                            const data = JSON.parse('$jsonData');
                            chart.setData({ candles: data });
                            chart.setAutoScale(true);
                        })();
                        """.trimIndent(), null
                    )
                } else {
                    Log.w(TAG, "JavaScript: updateChart ignored, WebView destroyed")
                }
            }
        } else {
            Log.w(TAG, "JavaScript: updateChart ignored, WebView destroyed")
        }
    }
}

/**
 * Enquadramento horizontal que o usuário deu ao gráfico com zoom ou arrasto, em unidades de vela da
 * DXCharts (`xStart`..`xEnd`). Fica no estado salvo da tela ([Saver]), para o gráfico recriado pelo
 * giro reabrir no mesmo trecho. Sem zoom nem arrasto, fica vazio, e o gráfico abre no enquadramento
 * padrão da largura da tela.
 *
 * A página o atualiza pela ponte do JavaScript, fora da thread principal.
 */
internal class ChartViewport(initial: DoubleArray? = null) {

    /** `[xStart, xEnd]`, ou `null` enquanto o usuário não mexeu no gráfico. */
    @Volatile
    var range: DoubleArray? = null
        private set

    init {
        if (initial != null && initial.size == 2) update(initial[0], initial[1])
    }

    /** Guarda o enquadramento informado pela página. Faixa vazia, invertida ou não finita é ignorada. */
    fun update(xStart: Double, xEnd: Double) {
        if (xStart.isFinite() && xEnd.isFinite() && xEnd > xStart) {
            range = doubleArrayOf(xStart, xEnd)
        }
    }

    companion object {
        val Saver: Saver<ChartViewport, DoubleArray> = Saver(
            save = { it.range },
            restore = { ChartViewport(it) }
        )
    }
}

/**
 * Monta o JSON que o `updateChart` do `chart.html` recebe, já escapado para ir entre aspas simples.
 *
 * @param viewport `[xStart, xEnd]` a repor na primeira carga de um WebView novo, como o recriado
 * pelo giro; `null` deixa o gráfico no enquadramento padrão.
 */
fun List<Candlestick>.toChartPayload(
    highlights: List<Map<String, Any?>> = emptyList(),
    viewport: DoubleArray? = null
): String {
    val candlesArray = JSONArray()
    for (item in this) {
        val jsonObject = JSONObject().apply {
            // DXCharts Lite expects keys: timestamp, open, close, hi, lo, volume
            put("timestamp", item.time)
            put("open", item.open)
            put("close", item.close)
            put("hi", item.high)
            put("lo", item.low)
            put("volume", item.volume ?: 0)
        }
        candlesArray.put(jsonObject)
    }

    val payload = JSONObject().apply {
        put("candles", candlesArray)
        if (highlights.isNotEmpty()) {
            val highlightsArray = JSONArray()
            for (h in highlights) {
                val hObj = JSONObject()
                h["type"]?.let { hObj.put("type", it) }
                h["from"]?.let { hObj.put("from", it) }
                h["to"]?.let { hObj.put("to", it) }
                (h["label"] as? Map<*, *>)?.let { labelMap ->
                    val lObj = JSONObject()
                    labelMap["text"]?.let { lObj.put("text", it) }
                    labelMap["placement"]?.let { lObj.put("placement", it) }
                    hObj.put("label", lObj)
                }
                highlightsArray.put(hObj)
            }
            put("highlights", highlightsArray)
        }
        if (viewport != null && viewport.size == 2) {
            put("viewport", JSONObject().apply {
                put("xStart", viewport[0])
                put("xEnd", viewport[1])
            })
        }
    }
    // Escape quotes to safely pass as a single-quoted JS string literal
    return payload.toString().replace("\"", "\\\"")
}
