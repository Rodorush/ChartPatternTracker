package br.com.rodorush.chartpatterntracker.util.provider.interfaces

import br.com.rodorush.chartpatterntracker.model.PatternItem

interface PatternProvider {
    /** Entrega os padrões numa chamada só de [onResult], com lista vazia quando não há nenhum. */
    fun fetchPatterns(onResult: (List<PatternItem>) -> Unit)

    /** Entrega o padrão numa chamada só de [onResult], com `null` quando ele não é achado. */
    fun fetchPatternById(patternId: String, onResult: (PatternItem?) -> Unit)
}
