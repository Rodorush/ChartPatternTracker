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

    @Query("DELETE FROM candlesticks WHERE ticker = :ticker AND timeframe = :timeframe AND time >= :from")
    suspend fun deleteFrom(ticker: String, timeframe: String, from: Long)

    /**
     * Troca as velas do par a partir de [from] pelas de [candlesticks], numa transação. A vela
     * de mesmo horário é regravada, e a que não está na lista sai: a Brapi retira velas que já
     * devolveu, como a das 17:00 que o intradiário traz depois do fechamento e perde na abertura
     * do pregão seguinte. As velas anteriores a [from] ficam.
     *
     * @param from início do trecho que a resposta cobre, em ms epoch.
     */
    @Transaction
    suspend fun replaceFrom(ticker: String, timeframe: String, from: Long, candlesticks: List<CandlestickEntity>) {
        deleteFrom(ticker, timeframe, from)
        insertAll(candlesticks)
    }
}