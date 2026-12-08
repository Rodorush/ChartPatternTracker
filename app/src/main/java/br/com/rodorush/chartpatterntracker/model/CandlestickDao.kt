package br.com.rodorush.chartpatterntracker.model

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface CandlestickDao {
    @Query("SELECT * FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe AND time >= :startTime ORDER BY time")
    suspend fun getCandlesticks(ticker: String, timeframe: String, startTime: Long): List<CandlestickEntity>

    @Query("SELECT MAX(time) FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe")
    suspend fun getLatestTimestamp(ticker: String, timeframe: String): Long?

    /**
     * Instante da leitura mais recente da série na Brapi, em ms epoch: o maior `lastUpdated`
     * das velas do par. `null` sem velas. É da série, e não da última vela, porque uma vela que
     * a Brapi deixe de devolver guardaria para sempre o carimbo antigo.
     */
    @Query("SELECT MAX(lastUpdated) FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe")
    suspend fun getLastFetchTime(ticker: String, timeframe: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(candlesticks: List<CandlestickEntity>)

    @Query("DELETE FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe AND time < :threshold")
    suspend fun deleteOld(ticker: String, timeframe: String, threshold: Long)

    @Query("DELETE FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe AND time >= :from AND lastUpdated < :readAt")
    suspend fun deleteReadBefore(ticker: String, timeframe: String, from: Long, readAt: Long)

    /**
     * Troca as velas do par a partir de [from] pelas de [candlesticks], numa transação. A vela
     * de mesmo horário é regravada, e a que não está na lista sai: a Brapi retira velas que já
     * devolveu, como a vela transitória que fecha o intradiário (horário da última cotação,
     * quatro preços iguais, volume 0), trocada na resposta seguinte pela vela do período. Ficam
     * as velas anteriores a [from] e as lidas da Brapi depois de [readAt], que vêm de uma busca
     * simultânea do mesmo par terminada antes desta.
     *
     * @param from início do trecho que a resposta cobre, em ms epoch.
     * @param readAt instante em que a função leu a resposta da Brapi, em ms epoch, como em
     * [CandlestickEntity.lastUpdated].
     */
    @Transaction
    suspend fun replaceFrom(
        ticker: String,
        timeframe: String,
        from: Long,
        readAt: Long,
        candlesticks: List<CandlestickEntity>
    ) {
        deleteReadBefore(ticker, timeframe, from, readAt)
        insertAll(candlesticks)
    }
}