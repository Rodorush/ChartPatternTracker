package br.com.rodorush.chartpatterntracker.ui.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.model.TimeframeItem
import br.com.rodorush.chartpatterntracker.ui.theme.ChartPatternTrackerTheme
import br.com.rodorush.chartpatterntracker.viewmodel.ScreeningViewModel
import br.com.rodorush.customlogs.Log

private const val TAG = "SelectTimeframesScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectTimeframesScreen(
    viewModel: ScreeningViewModel = viewModel(),
    onNavigateBack: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val timeframes = TimeframeItem.availableTimeframes
    val selectedTimeframes by viewModel.selectedTimeframes.collectAsState()

    // Marcações pelo valor do tempo gráfico, como "1d", no estado salvo da tela, que sobrevive à
    // recriação da Activity. O ViewModel as recebe nos pontos de saída, pela regra de selectionToSave.
    var checkedValues by rememberStepChecks(selectedTimeframes.map { it.value })

    fun saveSelectionIfChanged() {
        selectionToSave(timeframes, checkedValues, viewModel.selectedTimeframes.value) { it.value }
            ?.let(viewModel::updateSelectedTimeframes)
    }
    var searchText by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val filteredIndices = remember(searchText, timeframes, context) {
        timeframes.mapIndexedNotNull { index, timeframe ->
            val name = context.getString(timeframe.nameRes)
            if (name.contains(searchText, ignoreCase = true) || timeframe.value.contains(searchText, ignoreCase = true)) {
                index
            } else {
                null
            }
        }
    }
    val allChecked by viewModel.allTimeframesChecked.collectAsState()

    // Voltar da barra e do sistema: os dois levam ao passo 2. A lista é fixa e nunca vem vazia,
    // então a gravação sem condição não apaga a seleção salva.
    fun leaveStep() {
        viewModel.updateSelectedTimeframes(timeframes.filter { it.value in checkedValues })
        viewModel.setAllTimeframesChecked(allChecked)
        onNavigateBack()
    }
    BackHandler {
        Log.d(TAG, "Voltar do sistema")
        leaveStep()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            saveSelectionIfChanged()
                            onNavigateToProfile()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = stringResource(R.string.profile)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        TextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(stringResource(R.string.search_timeframes)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.search)
                                )
                            }
                        )
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val selected = timeframes.filter { it.value in checkedValues }
                    IconButton(onClick = { leaveStep() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        viewModel.updateSelectedTimeframes(selected)
                        Log.d(
                            TAG,
                            "Botão Home clicado, timeframes selecionados: ${selected.map { it.value }}"
                        )
                        onNavigateHome()
                    }) {
                        Icon(
                            Icons.Default.Home,
                            contentDescription = stringResource(R.string.home),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (selected.isEmpty()) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.select_at_least_one_timeframe),
                                    Toast.LENGTH_SHORT
                                ).show()
                                Log.d(TAG, "Buscar sem seleção")
                                return@IconButton
                            }
                            viewModel.updateSelectedTimeframes(selected)
                            viewModel.setAllTimeframesChecked(allChecked)
                            Log.d(
                                TAG,
                                "Botão Buscar clicado, timeframes selecionados: ${selected.map { it.value }}"
                            )
                            onNextClick()
                        }
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = stringResource(R.string.search),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .padding(16.dp)
                .fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.select_the_timeframes),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredIndices) { index ->
                    val timeframe = timeframes[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = timeframe.value in checkedValues,
                            onCheckedChange = { isChecked ->
                                checkedValues = if (isChecked) checkedValues + timeframe.value else checkedValues - timeframe.value
                                if (timeframes.all { it.value in checkedValues }) {
                                    viewModel.setAllTimeframesChecked(true)
                                } else if (timeframes.none { it.value in checkedValues }) {
                                    viewModel.setAllTimeframesChecked(false)
                                }
                            }
                        )
                        Text(
                            text = stringResource(timeframe.nameRes),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.step_3_of_3))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = allChecked,
                    onCheckedChange = { toggled ->
                        viewModel.setAllTimeframesChecked(toggled)
                        val values = timeframes.map { it.value }
                        checkedValues = if (toggled) checkedValues + values else checkedValues - values.toSet()
                    }
                )
                val selectedCount = timeframes.count { it.value in checkedValues }
                Text(
                    stringResource(R.string.total_count, selectedCount, timeframes.size)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SelectTimeframesScreenPreview() {
    ChartPatternTrackerTheme {
        SelectTimeframesScreen(onNavigateHome = {})
    }
}