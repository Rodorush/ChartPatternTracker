package br.com.rodorush.chartpatterntracker.model

import com.google.firebase.functions.FirebaseFunctionsException

/**
 * A cota diária de chamadas do usuário à `updateCandlesticks` acabou, ou o teto diário de
 * consultas à Brapi, comum a todos os usuários, e a função recusou a chamada antes de ir à Brapi.
 * As duas recusas chegam iguais e viram à meia-noite UTC. É uma recusa esperada
 * ([CallRefusedException]).
 *
 * @param retryAfterMs ms até a cota virar, como a função os mandou ([retryAfterOf]). `null`
 * quando a resposta não traz prazo válido e quando a recusa vem de [ExhaustedQuota], que lembra
 * a cota esgotada e não chama a função de novo.
 * @param cause a [FirebaseFunctionsException] original da chamada; `null` quando a recusa vem
 * de [ExhaustedQuota].
 */
class DailyQuotaExceededException(
    val retryAfterMs: Long?,
    cause: Throwable?
) : CallRefusedException("Cota diária da updateCandlesticks esgotada", cause)

/**
 * Valor de `details.reason` que a `updateCandlesticks` e a `listAssets` mandam na recusa por cota
 * ou pelo teto diário. É o mesmo `DAILY_QUOTA_REASON` de `functions/rateLimit.js`.
 */
internal const val DAILY_QUOTA_REASON = "daily-quota"

/** A cota vira à meia-noite UTC: prazo maior que um dia não é dela. */
private const val MAX_RETRY_AFTER_MS = 24L * 60 * 60 * 1000

/**
 * Diz se o erro da função é a recusa por cota diária ou teto diário esgotado: código
 * `RESOURCE_EXHAUSTED` com `details.reason` igual a [DAILY_QUOTA_REASON]. Sem o motivo, o
 * `RESOURCE_EXHAUSTED` é outra falha, como a sobrecarga da função, e não para as chamadas até
 * a cota virar.
 *
 * @param codeName o `name` de [FirebaseFunctionsException.code], pelo mesmo motivo de
 * [isIntervalNotInPlan].
 * @param details o `details` da [FirebaseFunctionsException].
 */
internal fun isDailyQuotaExceeded(codeName: String, details: Any?): Boolean =
    codeName == "RESOURCE_EXHAUSTED" &&
        (details as? Map<*, *>)?.get("reason") == DAILY_QUOTA_REASON

/**
 * Prazo até a cota virar, do `details.retryAfterMs` da recusa por cota. O número chega como o
 * SDK decodificou o JSON, e por isso é lido como [Number].
 *
 * @return os ms, ou `null` quando o campo falta, não é número ou está fora de (0, 24 h].
 */
internal fun retryAfterOf(details: Any?): Long? {
    val value = (details as? Map<*, *>)?.get("retryAfterMs") as? Number ?: return null
    return value.toLong().takeIf { it in 1..MAX_RETRY_AFTER_MS }
}
