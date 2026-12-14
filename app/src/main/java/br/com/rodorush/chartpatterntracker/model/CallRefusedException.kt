package br.com.rodorush.chartpatterntracker.model

/**
 * Recusa esperada da `updateCandlesticks`: o plano do token da Brapi não libera o par
 * ([IntervalNotInPlanException]) ou a cota diária do usuário acabou
 * ([DailyQuotaExceededException]). Não é defeito: quem a recebe não registra erro no
 * Crashlytics nem tenta a Brapi direta, e a série que o Room já tem, com o que a leitura do
 * Firestore trouxe, é servida como desatualizada
 * ([br.com.rodorush.chartpatterntracker.viewmodel.loadSeries]).
 */
sealed class CallRefusedException(message: String, cause: Throwable?) : Exception(message, cause)
