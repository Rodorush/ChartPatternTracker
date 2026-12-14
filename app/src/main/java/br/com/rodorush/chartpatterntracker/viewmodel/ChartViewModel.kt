package br.com.rodorush.chartpatterntracker.viewmodel

import android.content.SharedPreferences
import androidx.core.content.edit
import br.com.rodorush.customlogs.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.rodorush.chartpatterntracker.BuildConfig
import br.com.rodorush.chartpatterntracker.data.AlphaVantageDataSource
import br.com.rodorush.chartpatterntracker.data.AssetDataSource
import br.com.rodorush.chartpatterntracker.data.BrapiDataSource
import br.com.rodorush.chartpatterntracker.data.MockDataSource
import br.com.rodorush.chartpatterntracker.model.Candlestick
import br.com.rodorush.chartpatterntracker.model.CallRefusedException
import br.com.rodorush.chartpatterntracker.model.CandlestickRepository
import br.com.rodorush.chartpatterntracker.model.DailyQuotaExceededException
import br.com.rodorush.chartpatterntracker.model.IntervalNotInPlanException
import br.com.rodorush.chartpatterntracker.model.PatternDisplayMode
import br.com.rodorush.chartpatterntracker.model.PatternOccurrence
import br.com.rodorush.chartpatterntracker.model.closedCandles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Resultado da varredura de um par.
 *
 * @property stale `true` quando a série veio do Room vencido: a tela avisa que o par foi
 * varrido sobre dados que podem estar desatualizados.
 * @property emptySeries `true` quando a série do par veio sem velas, como a do ativo sem
 * negócios no período: a varredura avisa o par à parte das falhas de busca.
 */
data class ScreeningScan(
    val patterns: Map<String, List<PatternOccurrence>>,
    val stale: Boolean,
    val emptySeries: Boolean = false
)

/**
 * Por que a busca do gráfico não trouxe a série. A tela mostra o texto de cada um no idioma
 * do app.
 */
enum class ChartError {
    /** A série veio sem velas, como a do ativo sem negócios no período. */
    NO_CANDLES,

    /**
     * O plano do token da Brapi não libera o tempo gráfico para o ativo, e o Room não tem a
     * série.
     */
    NOT_IN_PLAN,

    /** A cota diária de chamadas do usuário à função acabou, e o Room não tem a série. */
    QUOTA_EXCEEDED,

    /**
     * Nenhuma fonte entregou a série, nem o Room vencido. Vale também para o pedido sem ticker
     * ou sem tempo gráfico e para o erro inesperado.
     */
    FETCH_FAILED
}

/**
 * Erro que o gráfico mostra para o resultado do [loadSeries] de um par.
 *
 * @return `null` quando a busca trouxe velas, inclusive as do Room vencido.
 */
internal fun chartErrorOf(outcome: Result<SeriesLoad>): ChartError? {
    val failure = outcome.exceptionOrNull()
    return when {
        failure is IntervalNotInPlanException -> ChartError.NOT_IN_PLAN
        failure is DailyQuotaExceededException -> ChartError.QUOTA_EXCEEDED
        failure != null -> ChartError.FETCH_FAILED
        outcome.getOrNull()?.candles.isNullOrEmpty() -> ChartError.NO_CANDLES
        else -> null
    }
}

/**
 * As ocorrências que terminam na última vela fechada, para o modo
 * [PatternDisplayMode.ONLY_RECENT]: cada uma tem de ser exatamente o fim de [closed].
 *
 * @param closed a série sobre a qual [detected] foi detectado ([closedCandles]), não a que o
 * gráfico mostra: com ela, a vela em formação seria sempre a última, e nenhuma ocorrência
 * terminaria nela.
 * @return só os padrões com alguma ocorrência que sobra.
 */
internal fun recentOccurrences(
    detected: Map<String, List<PatternOccurrence>>,
    closed: List<Candlestick>
): Map<String, List<PatternOccurrence>> {
    if (closed.isEmpty()) return emptyMap()
    return detected.mapValues { (_, occurrences) ->
        occurrences.filter { occ ->
            val k = occ.candles.size
            closed.size >= k && occ.candles == closed.takeLast(k)
        }
    }.filterValues { it.isNotEmpty() }
}

class ChartViewModel(
    private val preferences: SharedPreferences,
    private val repository: CandlestickRepository
) : ViewModel() {
    companion object {
        private const val TAG = "ChartViewModel"
        private const val PREF_PATTERN_DISPLAY_MODE = "pattern_display_mode"
    }

    private val _candlestickData = MutableStateFlow<List<Candlestick>>(emptyList())
    val candlestickData: StateFlow<List<Candlestick>> = _candlestickData

    private val _patternsData = MutableStateFlow<Map<String, List<PatternOccurrence>>>(emptyMap())
    val patternsData: StateFlow<Map<String, List<PatternOccurrence>>> = _patternsData

    private val _patternDisplayMode = MutableStateFlow(
        runCatching {
            PatternDisplayMode.valueOf(
                preferences.getString(PREF_PATTERN_DISPLAY_MODE, PatternDisplayMode.ALL.name)
                    ?: PatternDisplayMode.ALL.name
            )
        }.getOrDefault(PatternDisplayMode.ALL)
    )
    val patternDisplayMode: StateFlow<PatternDisplayMode> = _patternDisplayMode

    private val _currentSource = MutableStateFlow<AssetDataSource>(BrapiDataSource())
    val currentSource: StateFlow<AssetDataSource> = _currentSource

    private val _error = MutableStateFlow<ChartError?>(null)

    /**
     * Erro da última busca do [fetchData]; `null` enquanto ela corre e quando ela trouxe a
     * série.
     */
    val error: StateFlow<ChartError?> = _error

    private val fetch = ExclusiveJob(viewModelScope)

    /** Ligado enquanto a busca do último [fetchData] não terminou. */
    val isLoading: StateFlow<Boolean> = fetch.running

    private val _isStale = MutableStateFlow(false)

    /**
     * `true` quando a série de [candlestickData] veio do Room vencido, porque nenhuma fonte
     * respondeu; a tela avisa que ela pode estar desatualizada. Volta a `false` quando uma busca
     * do [fetchData] começa.
     */
    val isStale: StateFlow<Boolean> = _isStale

    private val sources = mapOf(
        "Brapi" to BrapiDataSource(),
        "Mock" to MockDataSource(),
        "AlphaVantage" to AlphaVantageDataSource()
    )

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { sharedPrefs, key ->
            if (key == PREF_PATTERN_DISPLAY_MODE) {
                val stored = sharedPrefs.getString(PREF_PATTERN_DISPLAY_MODE, PatternDisplayMode.ALL.name)
                    ?: PatternDisplayMode.ALL.name
                val newMode = runCatching { PatternDisplayMode.valueOf(stored) }
                    .getOrDefault(PatternDisplayMode.ALL)
                if (newMode != _patternDisplayMode.value) {
                    Log.d(TAG, "pattern_display_mode alterado via SharedPreferences para $newMode")
                    _patternDisplayMode.value = newMode
                    _patternsData.value = applyDisplayMode(lastDetectedPatterns, lastDetectedCandles)
                }
            }
        }

    init {
        preferences.registerOnSharedPreferenceChangeListener(preferenceListener)
        val savedSource = preferences.getString("data_source", "Brapi") ?: "Brapi"
        setDataSource(savedSource)
        if (BuildConfig.BRAPI_TOKEN.isBlank()) {
            Log.w(TAG, "BRAPI_TOKEN está vazio. Verifique BuildConfig.")
        } else {
            _currentSource.value.setApiKey(BuildConfig.BRAPI_TOKEN)
        }
    }

    fun setPatternDisplayMode(mode: PatternDisplayMode) {
        if (_patternDisplayMode.value == mode) return
        _patternDisplayMode.value = mode
        preferences.edit { putString(PREF_PATTERN_DISPLAY_MODE, mode.name) }
        _patternsData.value = applyDisplayMode(lastDetectedPatterns, lastDetectedCandles)
    }

    /** @param closed a série sobre a qual [detected] foi detectado, como em [recentOccurrences]. */
    private fun applyDisplayMode(
        detected: Map<String, List<PatternOccurrence>>,
        closed: List<Candlestick>
    ): Map<String, List<PatternOccurrence>> {
        return when (patternDisplayMode.value) {
            PatternDisplayMode.ALL -> detected
            PatternDisplayMode.ONLY_RECENT -> recentOccurrences(detected, closed)
        }
    }

    // Os dois andam juntos: a troca de modo refiltra o último achado sobre a série em que ele
    // foi detectado.
    private var lastDetectedPatterns: Map<String, List<PatternOccurrence>> = emptyMap()
    private var lastDetectedCandles: List<Candlestick> = emptyList()

    /**
     * Detecta os padrões só nas velas fechadas da [series] ([closedCandles]). A vela em formação
     * fica de fora, para o achado não sumir na releitura, quando a vela fechada a substitui.
     *
     * @return as ocorrências por ID de padrão e a série fechada sobre a qual foram detectadas.
     */
    private suspend fun detectOnClosed(
        patternIds: List<String>,
        series: List<Candlestick>,
        ticker: String,
        timeframe: String
    ): Pair<Map<String, List<PatternOccurrence>>, List<Candlestick>> {
        val closed = closedCandles(series, timeframe, System.currentTimeMillis())
        Log.d(TAG, "Detecção em $ticker-$timeframe sobre ${closed.size} de ${series.size} velas")
        return repository.detectPatterns(patternIds, closed) to closed
    }

    fun setDataSource(sourceName: String) {
        val newSource = sources[sourceName] ?: return
        _currentSource.value = newSource
        preferences.edit { putString("data_source", sourceName) }
        Log.d(TAG, "Fonte de dados alterada para: $sourceName")
    }

    fun setApiKey(apiKey: String) {
        if (apiKey.isBlank()) {
            Log.w(TAG, "Tentativa de definir API key vazia")
            return
        }
        _currentSource.value.setApiKey(apiKey)
        Log.d(TAG, "API key definida com sucesso")
    }

    private data class FetchRequest(
        val ticker: String,
        val range: String,
        val interval: String,
        val detectPatterns: Boolean,
        val patternIds: List<String>
    )

    /**
     * Busca a série do par e, com [detectPatterns], os padrões dela, e publica o resultado em
     * [candlestickData], [patternsData], [isStale] e [error], que diz o [ChartError] da busca sem
     * série. O erro da busca anterior sai quando a nova começa. [candlestickData] traz a série
     * inteira, e os padrões são só os das velas fechadas ([closedCandles]).
     *
     * A última chamada vence: ela cancela a busca anterior ainda em curso e só começa depois que
     * ela termina, para a anterior não gravar por cima, e [isLoading] segue ligado até ela
     * terminar. A exceção é o mesmo pedido de novo com a busca dele em curso, como quando a tela
     * volta à composição na recriação da Activity: a busca em curso segue, sem recomeçar nem
     * gastar outra chamada da `updateCandlesticks`.
     *
     * @param patternIds IDs dos padrões a detectar; ignorado sem [detectPatterns].
     */
    fun fetchData(
        ticker: String,
        range: String,
        interval: String,
        detectPatterns: Boolean = true,
        patternIds: List<String> = emptyList()
    ) {
        if (ticker.isBlank() || interval.isBlank()) {
            Log.e(TAG, "Ticker ou interval inválidos: ticker=$ticker, interval=$interval")
            _isStale.value = false
            _error.value = ChartError.FETCH_FAILED
            fetch.cancel()
            return
        }

        val request = FetchRequest(ticker, range, interval, detectPatterns, patternIds)
        val started = fetch.replace(request) {
            _isStale.value = false
            _error.value = null
            Log.d(TAG, "Iniciando fetchData para ticker=$ticker, range=$range, interval=$interval")
            try {
                val outcome = try {
                    val load = loadSeries(
                        ticker = ticker,
                        timeframe = interval,
                        fromRepository = { repository.fetchCandlesticks(ticker, interval, range) },
                        fromBrapi = {
                            Log.d(
                                TAG,
                                "Repositório falhou para $ticker-$interval; fonte direta: " +
                                    _currentSource.value.javaClass.simpleName
                            )
                            _currentSource.value.getHistoricalData(ticker, range, interval)
                        },
                        fromStaleCache = { repository.cachedCandlesticks(ticker, interval) }
                    )
                    Result.success(load)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CallRefusedException) {
                    // Recusa esperada, já registrada no repositório.
                    Result.failure(e)
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Erro ao obter dados remotos",
                        e,
                        "ticker" to ticker,
                        "interval" to interval,
                        "range" to range
                    )
                    Result.failure(e)
                }

                _error.value = chartErrorOf(outcome)
                val load = outcome.getOrNull()
                if (load != null && load.candles.isEmpty()) {
                    Log.w(TAG, "Nenhum dado retornado para $ticker-$interval")
                }
                _isStale.value = load?.stale == true

                val candlesticks = load?.candles.orEmpty()
                if (candlesticks.isEmpty()) {
                    _candlestickData.value = emptyList()
                    clearDetected()
                } else {
                    _candlestickData.value = candlesticks
                    if (detectPatterns) {
                        val (detected, closed) = detectOnClosed(patternIds, candlesticks, ticker, interval)
                        lastDetectedPatterns = detected
                        lastDetectedCandles = closed
                        _patternsData.value = applyDisplayMode(detected, closed)
                        Log.d(
                            TAG,
                            "Padrões detectados: " + detected.map { it.key to it.value.size }
                        )
                    } else {
                        clearDetected()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "Erro inesperado em fetchData",
                    e,
                    "ticker" to ticker,
                    "interval" to interval,
                    "range" to range
                )
                _candlestickData.value = emptyList()
                clearDetected()
                _error.value = ChartError.FETCH_FAILED
            }
            Log.d(TAG, "fetchData concluído")
        }
        if (!started) {
            Log.d(TAG, "fetchData($ticker,$interval) já em curso; segue a busca anterior")
        }
    }

    private fun clearDetected() {
        lastDetectedPatterns = emptyMap()
        lastDetectedCandles = emptyList()
        _patternsData.value = emptyMap()
    }

    /**
     * Executa detecção isolada para um único (ticker, interval) sem mutar o estado público
     * (`_candlestickData`, `_patternsData`, `isLoading`, `_error`). Usado pelo screening em
     * lote, onde o ChartViewModel é compartilhado e qualquer mutação causaria contaminação
     * cruzada entre iterações ou com a tela de gráfico ativa.
     *
     * A série vem de [loadSeries]: quando nem o repositório nem a fonte direta respondem, ou
     * quando a função recusa o par, vale a série vencida do Room, e o resultado sai marcado como
     * desatualizado. A detecção vê só as velas fechadas dela ([closedCandles]).
     *
     * @return ocorrências por ID de padrão; sem nenhuma e com [ScreeningScan.emptySeries] quando
     * a série veio sem velas.
     * @throws CallRefusedException quando a função recusa o par, pelo plano do token da Brapi ou
     * pela cota diária do usuário, e o Room não tem a série. A fonte direta não é tentada.
     * @throws Exception quando nenhuma fonte, nem o Room vencido, entrega a série, para o
     * chamador distinguir falha de busca de ausência de padrão.
     */
    suspend fun runScreening(
        ticker: String,
        range: String,
        interval: String,
        patternIds: List<String>
    ): ScreeningScan {
        if (ticker.isBlank() || interval.isBlank() || patternIds.isEmpty()) {
            return ScreeningScan(emptyMap(), stale = false)
        }
        val load = loadSeries(
            ticker = ticker,
            timeframe = interval,
            fromRepository = { repository.fetchCandlesticks(ticker, interval, range) },
            fromBrapi = {
                Log.d(TAG, "runScreening($ticker,$interval): repositório falhou, tentando a Brapi direta")
                _currentSource.value.getHistoricalData(ticker, range, interval)
            },
            fromStaleCache = { repository.cachedCandlesticks(ticker, interval) }
        )
        if (load.candles.isEmpty()) {
            Log.w(TAG, "runScreening($ticker,$interval): série sem velas")
            return ScreeningScan(emptyMap(), stale = false, emptySeries = true)
        }
        val (detected, _) = detectOnClosed(patternIds, load.candles, ticker, interval)
        return ScreeningScan(detected, load.stale)
    }

    /**
     * Varre o par só com a série que o Room guarda, sem conferir a validade, sem mutar o estado
     * público. É o recurso da varredura quando [runScreening] estoura o tempo limite: a rede
     * lenta não chega a falhar, e [loadSeries] não alcança o Room vencido. A detecção vê só as
     * velas fechadas dela ([closedCandles]).
     *
     * @return o resultado marcado como desatualizado, ou `null` quando o Room não tem a série.
     */
    suspend fun runStaleScreening(
        ticker: String,
        interval: String,
        patternIds: List<String>
    ): ScreeningScan? {
        val candlesticks = repository.cachedCandlesticks(ticker, interval)
        if (candlesticks.isEmpty()) return null
        Log.w(TAG, "runStaleScreening($ticker,$interval): tempo esgotado; série vencida do Room")
        val (detected, _) = detectOnClosed(patternIds, candlesticks, ticker, interval)
        return ScreeningScan(detected, stale = true)
    }

    fun getCandlestickDataAsJson(): String {
        val jsonArray = JSONArray()
        _candlestickData.value.forEach { candlestick ->
            val jsonObject = JSONObject().apply {
                put("time", candlestick.time)
                put("open", candlestick.open)
                put("high", candlestick.high)
                put("low", candlestick.low)
                put("close", candlestick.close)
                candlestick.volume?.let { put("volume", it) }
            }
            jsonArray.put(jsonObject)
        }
        return jsonArray.toString()
    }

    override fun onCleared() {
        preferences.unregisterOnSharedPreferenceChangeListener(preferenceListener)
        super.onCleared()
    }
}