package br.com.rodorush.chartpatterntracker.model

import br.com.rodorush.customlogs.Log
import com.google.firebase.auth.ktx.auth
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.ktx.functions
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import br.com.rodorush.chartpatterntracker.model.PatternOccurrence
import br.com.rodorush.chartpatterntracker.model.pattern.PatternDetectorRegistry

class CandlestickRepository(
    private val dao: CandlestickDao,
    private val firestoreService: FirestoreService
) {
    private val refusedPairs = RefusedPairs()
    private val emptyPairs = EmptyPairs()
    private val recentCalls = RecentCalls()
    private val exhaustedQuota = ExhaustedQuota()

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
     * Quando a função recusa o par pelo plano ou pela cota ([CallRefusedException]), o que a
     * leitura do Firestore trouxe vai para o Room do mesmo jeito antes de a recusa seguir, a menos
     * que o Room já tenha uma leitura mais nova, de uma busca simultânea do par; quem chama serve a
     * série do Room como desatualizada. Esgotada a cota do usuário, a função não é chamada de novo
     * até ela virar ([ExhaustedQuota]); o par recusado pelo plano não lê mais nem o Firestore
     * enquanto o app está aberto ([RefusedPairs]).
     *
     * @param range não é usado: a função busca sempre 3 meses.
     * @throws CallRefusedException quando a função recusa o par pelo plano do token da Brapi ou
     * pela cota diária do usuário.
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
                    val origin = refusedPairs.guard(ticker, timeframe) {
                        fetchRemote(ticker, timeframe, firestoreReadStart(latest, timeframe), today)
                    }
                    val finalCandlesticks = dao.getCandlesticks(ticker, timeframe, threeMonthsAgo).toCandlesticks()
                    Log.d(TAG, "fetchCandlesticks($ticker,$timeframe): ${finalCandlesticks.size} velas ($origin)")
                    finalCandlesticks
                }
            } catch (e: CallRefusedException) {
                // Recusa esperada: a primeira vira breadcrumb em callUpdateCandlesticks; as
                // seguintes vêm de RefusedPairs ou de ExhaustedQuota, sem chamar a função, só com Log.d.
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
     * Lê a série do Firestore a partir de [readStart] e, se ela está desatualizada, da função, e
     * grava no Room a resposta que vale. Quando a função recusa, grava a leitura do Firestore
     * antes de a recusa seguir ([keepOnRefusal]).
     *
     * @param today instante da busca, em ms epoch.
     * @return a origem do que foi gravado e quantas velas, para o log.
     * @throws CallRefusedException quando a função recusa o par.
     */
    private suspend fun fetchRemote(ticker: String, timeframe: String, readStart: Long, today: Long): String {
        val remote = firestoreService.fetchCandlesticks(ticker, timeframe, readStart, today)
        val remoteUpToDate = remote.candles.isNotEmpty() &&
            CandleFreshness.isUpToDate(remote.candles.last().time, remote.fetchedAt, today, timeframe)
        if (remoteUpToDate) {
            persist(ticker, timeframe, remote, readStart)
            return "origem=Firestore, gravadas=${remote.candles.size}"
        }
        // Com o Firestore desatualizado, vale só a resposta da função: ela traz os 3 meses e é
        // mais nova que a leitura do Firestore, feita antes da chamada.
        val fetched = try {
            // O RecentCalls fica por fora: a série vazia que ele devolve não pode chegar ao
            // EmptyPairs, que a lembraria como par sem velas.
            recentCalls.guard(ticker, timeframe, today) {
                emptyPairs.guard(ticker, timeframe, today) {
                    exhaustedQuota.guard(Firebase.auth.currentUser?.uid, today) {
                        callUpdateCandlesticks(ticker, timeframe, today)
                    }
                }
            }
        } catch (e: CallRefusedException) {
            keepOnRefusal(ticker, timeframe, remote, readStart)
            throw e
        }
        persist(ticker, timeframe, fetched, windowStart = null)
        return "origem=função, gravadas=${fetched.candles.size}"
    }

    /**
     * Grava no Room, na recusa da função, a leitura do Firestore desatualizada: sem a resposta
     * da função, ela é o mais novo que há, e a série servida na recusa é a do Room. Não grava se o
     * Room já tem leitura mais nova que a dela, de uma busca simultânea do par que a função
     * atendeu: a vela de mesmo horário seria trocada pela versão mais velha. A falha ao gravar
     * vai para o log e não substitui a recusa, para quem chama não a tratar como falha comum: o
     * gráfico mostraria a falha de busca em vez do motivo da recusa.
     */
    private suspend fun keepOnRefusal(
        ticker: String,
        timeframe: String,
        remote: RemoteCandlesticks,
        readStart: Long
    ) {
        try {
            val roomRead = dao.getLastFetchTime(ticker, timeframe) ?: 0L
            if (remote.fetchedAt < roomRead) {
                Log.d(TAG, "Recusa em $ticker-$timeframe: Room com leitura mais nova que a do Firestore, que não é gravada")
                return
            }
            persist(ticker, timeframe, remote, readStart)
        } catch (caught: Exception) {
            val e = if (caught is CancellationException) cancellationAsFailure(caught) else caught
            Log.e(
                TAG,
                "Erro ao gravar no Room a leitura do Firestore na recusa",
                e,
                "ticker" to ticker,
                "timeframe" to timeframe
            )
        }
    }

    /**
     * Grava no Room as velas de [fetched], carimbadas com o instante da leitura na Brapi. A
     * resposta completa substitui o trecho do Room a partir de [windowStart]
     * ([CandlestickDao.replaceFrom]); a que trouxe item inválido só regrava, porque o item pode
     * ser uma vela que o Room tem boa. Sem velas, nada muda.
     *
     * @param windowStart início do trecho que a resposta cobre, em ms epoch: o da leitura do
     * Firestore. `null` para a resposta da função, que cobre a janela inteira, desde a primeira
     * vela dela.
     */
    private suspend fun persist(
        ticker: String,
        timeframe: String,
        fetched: RemoteCandlesticks,
        windowStart: Long?
    ) {
        if (fetched.candles.isEmpty()) return
        val entities = fetched.candles.toEntities(ticker, timeframe, fetched.fetchedAt)
        if (fetched.complete) {
            val from = windowStart ?: fetched.candles.minOf { it.time }
            dao.replaceFrom(ticker, timeframe, from, fetched.fetchedAt, entities)
        } else {
            dao.insertAll(entities)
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
     * @throws CallRefusedException quando a função recusa o par pelo plano ou pela cota.
     */
    private suspend fun callUpdateCandlesticks(
        ticker: String,
        timeframe: String,
        calledAt: Long
    ): RemoteCandlesticks {
        val callable = Firebase.functions.getHttpsCallable("updateCandlesticks")
        val params = mapOf(
            "ticker" to ticker,
            "timeframe" to timeframe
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
            if (e is FirebaseFunctionsException && isDailyQuotaExceeded(e.code.name, e.details)) {
                // Breadcrumb sem Throwable, como a recusa por plano.
                val retryAfterMs = retryAfterOf(e.details)
                Log.w(TAG, "Cota diária da updateCandlesticks esgotada em $ticker-$timeframe; prazo=$retryAfterMs ms")
                throw DailyQuotaExceededException(retryAfterMs, e)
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