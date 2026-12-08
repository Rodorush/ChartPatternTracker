package br.com.rodorush.chartpatterntracker.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZonedDateTime

/**
 * As velas de base são as últimas que a Brapi devolveu para PETR4 no domingo 15/11/2026,
 * com o último pregão na sexta 13/11.
 */
class CandleFreshnessTest {

    private fun brt(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, B3Calendar.ZONE).toInstant().toEpochMilli()

    private val lastDaily = brt(2026, 11, 13)
    private val lastHourly = brt(2026, 11, 13, 16, 0)
    private val lastWeekly = brt(2026, 11, 9)
    private val lastMonthly = brt(2026, 11, 3)

    /**
     * Série lida da Brapi no último fechamento: isola a condição da vela do último pregão, que é
     * a que estes casos exercitam. A leitura vale pelo fechamento e não é do pregão em andamento,
     * então o intervalo de releitura não entra. As condições do instante da leitura têm os seus
     * casos no fim do arquivo.
     */
    private fun hasLatestCandle(latestCandleTime: Long, now: Long, timeframe: String): Boolean {
        val fetchedAt = B3Calendar.lastSettlement(Instant.ofEpochMilli(now)).toEpochMilli()
        return CandleFreshness.isUpToDate(latestCandleTime, fetchedAt, now, timeframe)
    }

    private fun assertAllUpToDate(now: Long) {
        assertTrue(hasLatestCandle(lastDaily, now, "1d"))
        assertTrue(hasLatestCandle(lastHourly, now, "1h"))
        assertTrue(hasLatestCandle(lastWeekly, now, "1wk"))
        assertTrue(hasLatestCandle(lastMonthly, now, "1mo"))
    }

    @Test
    fun `sabado com a vela do ultimo pregao esta atualizado`() {
        assertAllUpToDate(brt(2026, 11, 14, 12, 0))
    }

    @Test
    fun `domingo com a vela do ultimo pregao esta atualizado`() {
        assertAllUpToDate(brt(2026, 11, 15, 20, 0))
    }

    @Test
    fun `segunda antes da abertura ainda esta atualizado`() {
        assertAllUpToDate(brt(2026, 11, 16, 9, 59))
    }

    @Test
    fun `segunda na abertura desatualiza dia e semana mas nao o mes`() {
        val now = brt(2026, 11, 16, 10, 0)
        assertFalse(hasLatestCandle(lastDaily, now, "1d"))
        assertFalse(hasLatestCandle(lastHourly, now, "1h"))
        assertFalse(hasLatestCandle(lastWeekly, now, "1wk"))
        assertTrue(hasLatestCandle(lastMonthly, now, "1mo"))
    }

    @Test
    fun `vela da vespera de feriado vale ate o proximo pregao abrir`() {
        val thursday = brt(2026, 11, 19)
        assertTrue(hasLatestCandle(thursday, brt(2026, 11, 20, 12, 0), "1d"))
        assertTrue(hasLatestCandle(thursday, brt(2026, 11, 21, 12, 0), "1d"))
        assertTrue(hasLatestCandle(thursday, brt(2026, 11, 22, 12, 0), "1d"))
        assertTrue(hasLatestCandle(thursday, brt(2026, 11, 23, 9, 59), "1d"))
        assertFalse(hasLatestCandle(thursday, brt(2026, 11, 23, 10, 0), "1d"))
    }

    @Test
    fun `feriado na segunda mantem a vela de sexta`() {
        val friday = brt(2026, 10, 30)
        assertTrue(hasLatestCandle(friday, brt(2026, 11, 2, 12, 0), "1d"))
        assertFalse(hasLatestCandle(friday, brt(2026, 11, 3, 10, 0), "1d"))
    }

    @Test
    fun `semana que comeca na terca conta como a mesma semana`() {
        val tuesday = brt(2026, 11, 3)
        assertTrue(hasLatestCandle(tuesday, brt(2026, 11, 5, 15, 0), "1wk"))
        assertTrue(hasLatestCandle(tuesday, brt(2026, 11, 8, 12, 0), "1wk"))
        assertFalse(hasLatestCandle(tuesday, brt(2026, 11, 9, 10, 0), "1wk"))
    }

    @Test
    fun `carnaval mantem a vela de sexta ate a quarta de cinzas abrir`() {
        val friday = brt(2026, 2, 13)
        assertTrue(hasLatestCandle(friday, brt(2026, 2, 17, 12, 0), "1d"))
        assertTrue(hasLatestCandle(friday, brt(2026, 2, 18, 12, 59), "1d"))
        assertFalse(hasLatestCandle(friday, brt(2026, 2, 18, 13, 0), "1d"))
    }

    @Test
    fun `vela mensal vale ate o primeiro pregao do mes seguinte abrir`() {
        assertTrue(hasLatestCandle(lastMonthly, brt(2026, 11, 30, 15, 0), "1mo"))
        assertTrue(hasLatestCandle(lastMonthly, brt(2026, 12, 1, 9, 59), "1mo"))
        assertFalse(hasLatestCandle(lastMonthly, brt(2026, 12, 1, 10, 0), "1mo"))
    }

    @Test
    fun `durante o pregao so a vela do dia esta atualizada`() {
        val now = brt(2026, 11, 17, 15, 0)
        assertFalse(hasLatestCandle(brt(2026, 11, 16), now, "1d"))
        assertTrue(hasLatestCandle(brt(2026, 11, 17), now, "1d"))
    }

    @Test
    fun `serie sem vela esta desatualizada`() {
        assertFalse(hasLatestCandle(0, brt(2026, 11, 15, 12, 0), "1d"))
    }

    @Test
    fun `tempo grafico desconhecido usa o dia`() {
        assertTrue(hasLatestCandle(lastHourly, brt(2026, 11, 15, 12, 0), "4h"))
        assertFalse(hasLatestCandle(lastHourly, brt(2026, 11, 16, 10, 0), "4h"))
    }

    @Test
    fun `vela lida com o pregao aberto desatualiza no fechamento`() {
        val fetchedAt = brt(2026, 11, 13, 11, 56)
        assertTrue(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 13, 18, 59), "1d"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 13, 19, 0), "1d"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 14, 12, 0), "1d"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 15, 20, 0), "1d"))
    }

    @Test
    fun `vela lida depois do fechamento vale ate o proximo pregao abrir`() {
        val fetchedAt = brt(2026, 11, 13, 19, 0)
        assertTrue(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 13, 23, 0), "1d"))
        assertTrue(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 15, 20, 0), "1d"))
        assertTrue(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 16, 9, 59), "1d"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 16, 10, 0), "1d"))
    }

    @Test
    fun `intradiario lido com o pregao aberto tambem desatualiza no fechamento`() {
        val fetchedAt = brt(2026, 11, 13, 18, 30)
        assertTrue(CandleFreshness.isUpToDate(lastHourly, fetchedAt, brt(2026, 11, 13, 18, 59), "1h"))
        assertFalse(CandleFreshness.isUpToDate(lastHourly, fetchedAt, brt(2026, 11, 13, 19, 0), "1h"))
        assertFalse(CandleFreshness.isUpToDate(lastHourly, fetchedAt, brt(2026, 11, 14, 12, 0), "1h"))
    }

    @Test
    fun `vela lida na vespera de feriado depois do fechamento atravessa o feriado`() {
        val thursday = brt(2026, 11, 19)
        val fetchedAt = brt(2026, 11, 19, 20, 0)
        assertTrue(CandleFreshness.isUpToDate(thursday, fetchedAt, brt(2026, 11, 20, 20, 0), "1d"))
        assertTrue(CandleFreshness.isUpToDate(thursday, fetchedAt, brt(2026, 11, 23, 9, 59), "1d"))
    }

    @Test
    fun `semanal e mensal sao lidas de novo a cada fechamento`() {
        // Quarta 11/11, 12:00: a vela da semana e a do mês ainda estão em formação.
        val fetchedAt = brt(2026, 11, 11, 12, 0)
        assertTrue(CandleFreshness.isUpToDate(lastWeekly, fetchedAt, brt(2026, 11, 11, 18, 59), "1wk"))
        assertFalse(CandleFreshness.isUpToDate(lastWeekly, fetchedAt, brt(2026, 11, 11, 19, 0), "1wk"))
        assertTrue(CandleFreshness.isUpToDate(lastMonthly, fetchedAt, brt(2026, 11, 11, 18, 59), "1mo"))
        assertFalse(CandleFreshness.isUpToDate(lastMonthly, fetchedAt, brt(2026, 11, 12, 15, 0), "1mo"))
    }

    @Test
    fun `serie sem carimbo de leitura esta desatualizada`() {
        assertFalse(CandleFreshness.isUpToDate(lastDaily, 0, brt(2026, 11, 14, 12, 0), "1d"))
    }

    @Test
    fun `leitura do pregao sem a vela do periodo vale 15 min`() {
        // Segunda 16/11: a Brapi ainda não publicou a vela do dia nem a da semana.
        val fetchedAt = brt(2026, 11, 16, 10, 30)
        for ((latest, timeframe) in listOf(lastDaily to "1d", lastWeekly to "1wk")) {
            assertTrue(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 16, 10, 44), timeframe))
            assertFalse(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 16, 10, 45), timeframe))
        }
    }

    @Test
    fun `intradiario lido no pregao vale a duracao de uma vela`() {
        val latest = brt(2026, 11, 17, 10, 0)
        val fetchedAt = brt(2026, 11, 17, 10, 30)
        assertTrue(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 11, 29), "1h"))
        assertFalse(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 11, 30), "1h"))
        assertTrue(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 10, 59), "30m"))
        assertFalse(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 11, 0), "30m"))
    }

    @Test
    fun `intradiario curto lido no pregao vale 15 min`() {
        val latest = brt(2026, 11, 17, 10, 25)
        val fetchedAt = brt(2026, 11, 17, 10, 30)
        for (timeframe in listOf("1m", "5m", "15m")) {
            assertTrue(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 10, 44), timeframe))
            assertFalse(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 10, 45), timeframe))
        }
    }

    @Test
    fun `intradiario do dia lido no pregao desatualiza mesmo com a vela de hoje`() {
        // Antes, a vela das 10:00 segurava a série 1h até o fechamento.
        val latest = brt(2026, 11, 17, 10, 0)
        val fetchedAt = brt(2026, 11, 17, 10, 30)
        assertFalse(CandleFreshness.isUpToDate(latest, fetchedAt, brt(2026, 11, 17, 15, 0), "1h"))
    }

    @Test
    fun `leitura de antes da abertura nao conta como leitura do pregao`() {
        val fetchedAt = brt(2026, 11, 16, 9, 55)
        assertTrue(CandleFreshness.isUpToDate(lastHourly, fetchedAt, brt(2026, 11, 16, 9, 59), "1h"))
        assertFalse(CandleFreshness.isUpToDate(lastHourly, fetchedAt, brt(2026, 11, 16, 10, 5), "1h"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, brt(2026, 11, 16, 10, 5), "1d"))
    }

    @Test
    fun `carimbo a frente do relogio do aparelho nao conta pelo intervalo`() {
        // Aparelho 20 min atrasado: a leitura do servidor parece feita no futuro. Quem segura o
        // par nesse caso é o RecentCalls, no relógio do aparelho.
        val now = brt(2026, 11, 17, 10, 30)
        val fetchedAt = now + 20 * 60_000L
        assertFalse(CandleFreshness.isUpToDate(brt(2026, 11, 17, 10, 0), fetchedAt, now, "1h"))
        assertFalse(CandleFreshness.isUpToDate(lastDaily, fetchedAt, now, "1d"))
    }

    @Test
    fun `vela diaria do pregao lida nele vale ate o fechamento`() {
        val today = brt(2026, 11, 17)
        val fetchedAt = brt(2026, 11, 17, 11, 20)
        assertTrue(CandleFreshness.isUpToDate(today, fetchedAt, brt(2026, 11, 17, 18, 59), "1d"))
        assertFalse(CandleFreshness.isUpToDate(today, fetchedAt, brt(2026, 11, 17, 19, 0), "1d"))
    }
}
