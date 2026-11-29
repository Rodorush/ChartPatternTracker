package br.com.rodorush.chartpatterntracker.model

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ktx.firestoreSettings
import kotlinx.coroutines.tasks.await

/**
 * Velas que vieram do backend, do Firestore ou da resposta da `updateCandlesticks`.
 *
 * @property fetchedAt instante em que a função leu a série da Brapi, em ms epoch. Do
 * Firestore, é o maior `fetchedAt` dos documentos lidos, e `0` quando nenhum traz o campo.
 * @property complete `false` quando a fonte trouxe item que não é vela válida e ficou de fora.
 * Nesse caso a resposta só regrava velas no Room, sem apagar a cópia que ele já tinha.
 */
data class RemoteCandlesticks(val candles: List<Candlestick>, val fetchedAt: Long, val complete: Boolean = true)

class FirestoreService(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    init {
        // Habilitar cache offline (apenas se ainda não configurado)
        if (!db.firestoreSettings.isPersistenceEnabled) {
            db.firestoreSettings = firestoreSettings {
                isPersistenceEnabled = true
            }
        }
    }

    /**
     * Lê de `candlesticks/{ticker}/{timeframe}` as velas com início entre [startTime] e
     * [endTime], em ms epoch, as duas pontas incluídas.
     */
    suspend fun fetchCandlesticks(
        ticker: String,
        timeframe: String,
        startTime: Long,
        endTime: Long
    ): RemoteCandlesticks {
        val snapshot = db.collection("candlesticks")
            .document(ticker)
            .collection(timeframe)
            .whereGreaterThanOrEqualTo("time", startTime)
            .whereLessThanOrEqualTo("time", endTime)
            .orderBy("time", Query.Direction.ASCENDING)
            .get()
            .await()

        val candles = snapshot.documents.mapNotNull { doc ->
            try {
                Candlestick(
                    time = doc.getLong("time") ?: return@mapNotNull null,
                    open = doc.getDouble("open")?.toFloat() ?: return@mapNotNull null,
                    high = doc.getDouble("high")?.toFloat() ?: return@mapNotNull null,
                    low = doc.getDouble("low")?.toFloat() ?: return@mapNotNull null,
                    close = doc.getDouble("close")?.toFloat() ?: return@mapNotNull null,
                    volume = doc.getLong("volume")
                )
            } catch (e: Exception) {
                null
            }
        }
        // O maior, e não o do último documento: a consulta pode trazer documentos de fora da
        // janela da última chamada, e os gravados antes de a função apagar o que a Brapi deixou
        // de devolver, todos com carimbo mais antigo.
        val fetchedAt = snapshot.documents.maxOfOrNull { (it.get("fetchedAt") as? Number)?.toLong() ?: 0L } ?: 0L
        return RemoteCandlesticks(candles, fetchedAt, complete = candles.size == snapshot.size())
    }
}