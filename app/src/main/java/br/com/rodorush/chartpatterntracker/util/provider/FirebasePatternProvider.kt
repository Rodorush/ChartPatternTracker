package br.com.rodorush.chartpatterntracker.util.provider

import br.com.rodorush.chartpatterntracker.model.PatternItem
import br.com.rodorush.chartpatterntracker.model.pattern.PatternDetectorRegistry
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.PatternProvider
import br.com.rodorush.customlogs.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source

/**
 * Padrões da coleção `candlestick_patterns`, lidos primeiro da cópia local do Firestore
 * ([readCacheFirst]): sem rede, a tela abre com ela. A lista usa a cópia só quando ela está
 * completa ([coversDetectors]) e traz só os padrões que têm detector ([withDetectors]).
 */
class FirebasePatternProvider : PatternProvider {
    private val patterns get() = FirebaseFirestore.getInstance().collection("candlestick_patterns")

    override fun fetchPatterns(onResult: (List<PatternItem>) -> Unit) {
        readCacheFirst(
            readCache = { onRead ->
                patterns.get(Source.CACHE)
                    .addOnSuccessListener { snapshot ->
                        val cached = snapshot.toPatterns()
                        val complete = cached.coversDetectors(PatternDetectorRegistry.registeredIds())
                        Log.d(TAG, "${cached.size} padrões da cópia local${if (complete) "" else ", incompleta"}")
                        onRead(cached.takeIf { complete })
                    }
                    .addOnFailureListener { onRead(null) }
            },
            readServer = { onRead ->
                patterns.get()
                    .addOnSuccessListener { snapshot ->
                        val loaded = snapshot.toPatterns()
                        Log.d(TAG, "${loaded.size} padrões ${snapshot.metadata.origin()}")
                        onRead(loaded)
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Padrões não vieram do servidor: ${e.message}")
                        onRead(null)
                    }
            },
            onResult = { loaded ->
                val all = loaded.orEmpty()
                val listed = all.withDetectors(PatternDetectorRegistry.registeredIds())
                if (listed.size < all.size) {
                    val dropped = all.map { it.id } - listed.map { it.id }.toSet()
                    Log.i(TAG, "${dropped.size} padrões sem detector fora da lista: $dropped")
                }
                onResult(listed)
            }
        )
    }

    override fun fetchPatternById(patternId: String, onResult: (PatternItem?) -> Unit) {
        val document = patterns.document(patternId)
        readCacheFirst(
            readCache = { onRead ->
                document.get(Source.CACHE)
                    .addOnSuccessListener { snapshot ->
                        val cached = snapshot.takeIf { it.exists() }?.toObject(PatternItem::class.java)
                        Log.d(TAG, "Padrão $patternId ${if (cached != null) "da" else "fora da"} cópia local")
                        onRead(cached)
                    }
                    .addOnFailureListener { onRead(null) }
            },
            readServer = { onRead ->
                document.get()
                    .addOnSuccessListener { snapshot ->
                        Log.d(TAG, "Padrão $patternId ${snapshot.metadata.origin()}")
                        onRead(snapshot.takeIf { it.exists() }?.toObject(PatternItem::class.java))
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Padrão $patternId não veio do servidor: ${e.message}")
                        onRead(null)
                    }
            },
            onResult = onResult
        )
    }

    private fun QuerySnapshot.toPatterns(): List<PatternItem> =
        documents.mapNotNull { it.toObject(PatternItem::class.java) }

    /** Sem rede, o `get()` padrão acaba devolvendo a cópia local, e o log diz isso. */
    private fun SnapshotMetadata.origin() =
        if (isFromCache) "da leitura padrão, servida pela cópia local" else "do servidor"

    companion object {
        private const val TAG = "FirebasePatternProvider"
    }
}

/**
 * A cópia local da lista serve só se traz todos os padrões que o app detecta. A cópia parcial,
 * de documentos lidos um a um ou em parte descartados pelo Firestore, e a de antes de uma versão
 * do app com padrão novo vão ao servidor.
 */
internal fun List<PatternItem>.coversDetectors(detectorIds: Collection<String>): Boolean =
    isNotEmpty() && map { it.id }.containsAll(detectorIds)

/**
 * A lista mostra só os padrões que o app detecta, na ordem em que vieram. O documento de um padrão
 * novo entra no Firestore antes da versão que traz o detector, e nas versões anteriores ele seria
 * marcado e nunca acharia nada.
 */
internal fun List<PatternItem>.withDetectors(detectorIds: Collection<String>): List<PatternItem> {
    val ids = detectorIds.toSet()
    return filter { it.id in ids }
}

/**
 * Entrega a cópia local quando ela existe e deixa a leitura no servidor só para atualizá-la para
 * a próxima vez; sem a cópia, entrega o que o servidor devolver. [onResult] é chamado uma vez só.
 *
 * O `get()` sem `Source` do Firestore pode esperar o servidor por minutos sem rede, mesmo com a
 * cópia no aparelho. Os padrões só mudam junto com o app, que precisa do detector de cada um, então
 * a cópia completa basta para abrir a tela, e a edição de um texto aparece na entrada seguinte.
 *
 * @param readCache lê a cópia local e passa `null` quando ela não tem o dado ou a leitura falha.
 * @param readServer lê no servidor e passa `null` quando a leitura falha.
 * @param onResult recebe a cópia ou, sem ela, o resultado do servidor. Sem cópia e sem servidor
 * que responda, não é chamado até o servidor responder.
 */
internal fun <T : Any> readCacheFirst(
    readCache: (onRead: (T?) -> Unit) -> Unit,
    readServer: (onRead: (T?) -> Unit) -> Unit,
    onResult: (T?) -> Unit
) {
    readCache { cached ->
        if (cached != null) {
            onResult(cached)
            readServer { }
        } else {
            readServer(onResult)
        }
    }
}
