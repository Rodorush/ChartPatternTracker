package br.com.rodorush.chartpatterntracker.model

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cache local no SQLite do aparelho, com o banco em memória. Durante o pregão, o intervalo de
 * releitura do [CandleFreshness] conta a partir de [CandlestickDao.getLastFetchTime]. A função
 * devolve sempre os 3 meses, então a leitura que não trouxe vela nova tem de regravar o carimbo
 * das velas que já estavam no Room. Sem isso, o par chamaria a função em toda busca.
 *
 * Os nomes usam `_` porque o Android só aceita espaço em nome de método a partir da API 30.
 */
@RunWith(AndroidJUnit4::class)
class CandlestickDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: CandlestickDao

    private val day = 24 * 60 * 60_000L
    private val candles = (1..3).map { i ->
        Candlestick(time = i * day, open = 10f, high = 12f, low = 9f, close = 11f, volume = 100L)
    }

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        dao = db.candlestickDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun releitura_sem_vela_nova_regrava_o_carimbo_da_serie() = runBlocking {
        dao.insertAll(candles.toEntities("PETR4", "1d", lastUpdated = 1_000L))
        dao.insertAll(candles.toEntities("PETR4", "1d", lastUpdated = 2_000L))

        assertEquals(2_000L, dao.getLastFetchTime("PETR4", "1d"))
        val stored = dao.getCandlesticks("PETR4", "1d", 0)
        assertEquals(candles.map { it.time }, stored.map { it.time })
        assertEquals(listOf(2_000L), stored.map { it.lastUpdated }.distinct())
    }

    @Test
    fun releitura_substitui_a_vela_em_formacao() = runBlocking {
        dao.insertAll(candles.toEntities("PETR4", "1d", lastUpdated = 1_000L))
        val closed = candles.last().copy(close = 11.5f)
        dao.insertAll(listOf(closed).toEntities("PETR4", "1d", lastUpdated = 2_000L))

        val stored = dao.getCandlesticks("PETR4", "1d", 0)
        assertEquals(candles.size, stored.size)
        assertEquals(11.5f, stored.last().close)
        assertEquals(2_000L, dao.getLastFetchTime("PETR4", "1d"))
    }

    @Test
    fun carimbo_e_de_cada_par() = runBlocking {
        dao.insertAll(candles.toEntities("PETR4", "1d", lastUpdated = 1_000L))
        dao.insertAll(candles.toEntities("PETR4", "1h", lastUpdated = 2_000L))
        dao.insertAll(candles.toEntities("VALE3", "1d", lastUpdated = 3_000L))

        assertEquals(1_000L, dao.getLastFetchTime("PETR4", "1d"))
        assertEquals(2_000L, dao.getLastFetchTime("PETR4", "1h"))
        assertEquals(3_000L, dao.getLastFetchTime("VALE3", "1d"))
    }
}
