package br.com.rodorush.chartpatterntracker.ui.component

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import br.com.rodorush.chartpatterntracker.R

/**
 * Campo de busca da barra superior das listas (padrões, ativos, tempos gráficos, resultados e
 * cotações). Fica numa linha só: o Enter do teclado é a ação de buscar, que só fecha o teclado,
 * porque a lista já filtra a cada tecla. Quebra de linha que chegue por colagem ou teclado
 * físico é descartada, para não sobrar um `\n` no filtro e esvaziar a lista.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    TextField(
        value = value,
        onValueChange = { onValueChange(withoutLineBreaks(it)) },
        modifier = modifier,
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.search)
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() })
    )
}

internal fun withoutLineBreaks(text: String): String = text.filterNot { it == '\n' || it == '\r' }
