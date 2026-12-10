package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.ktx.functions
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import br.com.rodorush.chartpatterntracker.BuildConfig
import br.com.rodorush.chartpatterntracker.model.PatternOccurrence
import br.com.rodorush.chartpatterntracker.model.pattern.PatternDetectorRegistry

class CandlestickRepository(
    private val dao: CandlestickDao,
    private val firestoreService: FirestoreService
) {
    private val refusedPairs = RefusedPairs()
    private val emptyPairs = EmptyPairs()
    private val recentCalls = RecentCalls()

    /**
     * Velas dos últimos 90 dias do par, pelo cache em camadas: o Room, depois o Firestore e,
     * por fim, a `updateCandlesticks`, que consulta a Brapi. Cada camada só serve enquanto
     * [CandleFreshness.isUpToDate] a der como atualizada. Quando a função acabou de responder
     * sem velas, ela não é chamada de novo até o próximo fechamento ([EmptyPairs]).
     *
     * A leitura de qualquer usuário conta: durante o pregão, a série que outro usuário leu há
     * menos que o intervalo de releitura vem do Firestore, sem chamar a função, e o intervalo
     * passa a contar daquela leitura. Enquanto o app está aberto, a função também não é chamada de
     * novo para o par que este aparelho leu há menos que o intervalo, contado no relógio dele
     * ([RecentCalls]).
     *
     * O que chega do Firestore ou da função substitui no Room o trecho da série que a resposta
     * cobre ([CandlestickDao.replaceFrom]): a vela de mesmo horário é regravada, porque a última
     * pode ter sido lida em formação e a versão fechada tem de substituí-la, e a que não veio de
     * novo sai, como a vela transitória que a Brapi põe no fim do intradiário, com o horário da
     * última cotação (depois do fechamento, a das 17:00), e retira depois. A resposta da função
     * cobre a janela inteira; a do Firestore, de uma duração de vela antes da última do Room em
     * diante ([firestoreReadStart]), para alcançar a vela em formação que, no intradiário, fica
     * antes da transitória. O que está antes desse trecho só sai, ou é regravado, numa leitura pela função.
     * A vela lida por uma busca simultânea mais nova fica, e a resposta com item inválido só
     * regrava, sem apagar. Cada vela vai para o Room com o instante em que a função a leu da Brapi.
     *
     * @param range não é usado: a função busca sempre 3 meses.
     * @throws IntervalNotInPlanException quando o plano do token da Brapi recusa o par.
     */
    suspend fun fetchCandlesticks(ticker: String, timeframe: String, range: String = "3mo"): List<Candlestick> {
        return withContext(Dispatchers.IO) {
            val today = System.currentTimeMillis()
            val threeMonthsAgo = today - NINETY_DAYS_MS
            val latest = dao.getLatestTimestamp(ticker, timeframe) ?: 0
            val lastFetch = dao.getLastFetchTime(ticker, timeframe) ?: 0

            try {
                val existingCandlesticks = dao.getCandlesticks(ticker, timeframe, threeMonthsAgo).toCandlesticks()

                if (CandleFreshness.isUpToDate(latest, lastFetch, today, timeframe) && latest >= threeMonthsAgo && existingCandlesticks.isNotEmpty()) {
                    Log.d(TAG, "fetchCandlesticks($ticker,$timeframe): cache local com ${existingCandlesticks.size} velas")
                    existingCandlesticks
                } else {
                    val readStart = firestoreReadStart(latest, timeframe)
                    val remote = firestoreService.fetchCandlesticks(ticker, timeframe, readStart, today)
                    val remoteUpToDate = remote.candles.isNotEmpty() &&
                        CandleFreshness.isUpToDate(remote.candles.last().time, remote.fetchedAt, today, timeframe)
                    // Com o Firestore desatualizado, vale só a resposta da função: ela traz os
                    // 3 meses e é mais nova que a leitura do Firestore, feita antes da chamada.
                    val fetched = if (remoteUpToDate) {
                        remote
                    } else {
                        // O RecentCalls fica por fora: a série vazia que ele devolve não pode
                        // chegar ao EmptyPairs, que a lembraria como par sem velas.
                        recentCalls.guard(ticker, timeframe, today) {
                            refusedPairs.guard(ticker, timeframe) {
                                emptyPairs.guard(ticker, timeframe, today) {
                                    callUpdateCandlesticks(ticker, timeframe, today)
                                }
                            }
                        }
                    }

                    if (fetched.candles.isNotEmpty()) {
                        val entities = fetched.candles.toEntities(ticker, timeframe, fetched.fetchedAt)
                        if (fetched.complete) {
                            // A função traz a janela inteira; a consulta ao Firestore começa em readStart.
                            val windowStart = if (remoteUpToDate) readStart else fetched.candles.minOf { it.time }
                            dao.replaceFrom(ticker, timeframe, windowStart, fetched.fetchedAt, entities)
                        } else {
                            // O item inválido pode ser uma vela que o Room tem boa: só regrava.
                            dao.insertAll(entities)
                        }
                    }

                    val finalCandlesticks = dao.getCandlesticks(ticker, timeframe, threeMonthsAgo).toCandlesticks()
                    val source = if (remoteUpToDate) "Firestore" else "função"
                    Log.d(TAG, "fetchCandlesticks($ticker,$timeframe): ${finalCandlesticks.size} velas (origem=$source, gravadas=${fetched.candles.size})")
                    finalCandlesticks
                }
            } catch (e: IntervalNotInPlanException) {
                // Recusa esperada: a primeira do par vira breadcrumb em callUpdateCandlesticks;
                // as seguintes vêm de RefusedPairs, sem chamar a função, só com Log.d.
                throw e
            } catch (caught: Exception) {
                val e = if (caught is CancellationException) cancellationAsFailure(caught) else caught
                Log.e(
                    TAG,
                    "Erro em fetchCandlesticks",
                    e,
                    "ticker" to ticker,
                    "timeframe" to timeframe
                )
                throw e
            }
        }
    }

    /**
     * Velas dos últimos 90 dias que o Room guarda para o par, sem conferir se a série ainda
     * vale: pode estar vencida. É a última tentativa quando nenhuma fonte responde, e quem a
     * usa avisa que os dados podem estar desatualizados. Lista vazia quando o par nunca foi lido.
     */
    suspend fun cachedCandlesticks(ticker: String, timeframe: String): List<Candlestick> {
        return withContext(Dispatchers.IO) {
            val threeMonthsAgo = System.currentTimeMillis() - NINETY_DAYS_MS
            dao.getCandlesticks(ticker, timeframe, threeMonthsAgo).toCandlesticks()
        }
    }

    /**
     * @param calledAt instante da chamada, em ms epoch. Vira o carimbo da leitura quando a
     * resposta não traz `fetchedAt`.
     * @throws IllegalStateException quando a resposta não traz lista de velas válidas
     * ([parseUpdateCandlesticksResponse]).
     */
    private suspend fun callUpdateCandlesticks(
        ticker: String,
        timeframe: String,
        calledAt: Long
    ): RemoteCandlesticks {
        val callable = Firebase.functions.getHttpsCallable("updateCandlesticks")
        val params = mapOf(
            "ticker" to ticker,
            "timeframe" to timeframe,
            "brapiToken" to BuildConfig.BRAPI_TOKEN
        )
        try {
            val result = callable.call(params).await()
            val response = parseUpdateCandlesticksResponse(result.data, calledAt)
            val candles = response.remote.candles
            Log.d(TAG, "updateCandlesticks($ticker,$timeframe): ${candles.size} velas recebidas")
            if (response.discarded > 0) {
                Log.e(
                    TAG,
                    "Itens descartados na resposta da updateCandlesticks",
                    IllegalStateException("${response.discarded} itens sem vela válida, ${candles.size} velas aproveitadas"),
                    "ticker" to ticker,
                    "timeframe" to timeframe
                )
            }
            return response.remote
        } catch (caught: Exception) {
            val e = if (caught is CancellationException) cancellationAsFailure(caught) else caught
            if (e is FirebaseFunctionsException && isIntervalNotInPlan(e.code.name, e.details)) {
                // Sem Throwable, fica só como breadcrumb e não vira não fatal no Crashlytics.
                // O par vai no texto, não em pares chave/valor: esses viram custom keys, que
                // ficariam presas ao próximo crash sem relação com a recusa.
                Log.w(TAG, "Intervalo fora do plano do token da Brapi: $ticker-$timeframe")
                throw IntervalNotInPlanException(ticker, timeframe, e)
            }
            Log.e(
                TAG,
                "Erro ao chamar updateCandlesticks",
                e,
                "ticker" to ticker,
                "timeframe" to timeframe
            )
            throw e
        }
    }

    suspend fun clearOldData(ticker: String, timeframe: String, thresholdDays: Long = 180) {
        val threshold = System.currentTimeMillis() - thresholdDays * ONE_DAY_MS
        dao.deleteOld(ticker, timeframe, threshold)
    }

    suspend fun detectPattern(patternId: String, candlesticks: List<Candlestick>): List<PatternOccurrence> {
        return withContext(Dispatchers.Default) {
            val detector = PatternDetectorRegistry.get(patternId)
            if (detector == null) {
                Log.w(TAG, "Nenhum detector encontrado para $patternId")
                emptyList()
            } else {
                detector.detect(candlesticks)
            }
        }
    }

    suspend fun detectPatterns(patternIds: List<String>, candlesticks: List<Candlestick>): Map<String, List<PatternOccurrence>> {
        val results = mutableMapOf<String, List<PatternOccurrence>>()
        for (id in patternIds) {
            results[id] = detectPattern(id, candlesticks)
        }
        return results
    }

    private companion object {
        const val TAG = "CandlestickRepository"
        const val ONE_DAY_MS = 24L * 60 * 60 * 1000
        const val NINETY_DAYS_MS = 90L * ONE_DAY_MS
    }
}

/**
 * Separa os dois cancelamentos que o `await()` de uma Task do Firebase lança como
 * [CancellationException]. O da coroutine (Voltar, troca de seleção, tempo limite da varredura)
 * é relançado aqui, para passar adiante sem log: com `Log.e` e a exceção, viraria não fatal no
 * Crashlytics. Com a coroutine ativa, quem cancelou foi a própria Task, e isso é falha comum.
 *
 * @return a falha que substitui o cancelamento da Task, sem ser [CancellationException], para
 * quem chama registrá-la e cair na próxima fonte.
 * @throws CancellationException quando a coroutine foi cancelada.
 */
internal suspend fun cancellationAsFailure(e: CancellationException): IllegalStateException {
    currentCoroutineContext().ensureActive()
    return IllegalStateException("Task do Firebase cancelada com a busca ativa", e)
}

/**
 * Início da leitura do Firestore e do trecho do Room que ela substitui: uma duração de vela antes
 * da última do Room. No intradiário, com o pregão aberto, a última vela do Room é a transitória
 * que a Brapi põe no fim da série, com o horário da última cotação, e a vela em formação fica
 * antes dela, a menos de uma duração: o recuo a alcança. Lida a partir da transitória, a versão
 * fechada dessa vela só chegaria ao Room numa leitura pela função. No `1d`, no `1wk` e no `1mo`,
 * a vela em formação é a última, e o recuo traz no máximo a anterior.
 *
 * @param latest início da última vela do Room, em ms epoch. `0` quando o Room não tem a série,
 * e então a leitura também começa em `0`.
 * @param timeframe intervalo no formato da Brapi, como em [TimeframeItem.value]. Fora de
 * [TimeframeItem.availableTimeframes], a leitura começa em [latest].
 * @return o início, em ms epoch, nunca negativo.
 */
internal fun firestoreReadStart(latest: Long, timeframe: String): Long {
    val duration = TimeframeItem.fromValue(timeframe)?.durationMillis ?: return latest
    return (latest - duration).coerceAtLeast(0L)
}