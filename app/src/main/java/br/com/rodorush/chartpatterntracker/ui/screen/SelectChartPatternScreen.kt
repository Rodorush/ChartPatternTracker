package br.com.rodorush.chartpatterntracker.ui.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.BottomAppBar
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.model.PatternItem
import br.com.rodorush.chartpatterntracker.ui.theme.ChartPatternTrackerTheme
import br.com.rodorush.chartpatterntracker.util.LocalPatternProvider
import br.com.rodorush.chartpatterntracker.util.loadImageUrlFromStorage
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockPatternListProvider
import br.com.rodorush.chartpatterntracker.viewmodel.ScreeningViewModel
import br.com.rodorush.customlogs.Log
import coil.compose.AsyncImage
import coil.request.ImageRequest

private const val TAG = "SelectChartPatternScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectChartPatternScreen(
    viewModel: ScreeningViewModel = viewModel(),
    onNavigateBack: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onNavigateToDetails: (String) -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val patternProvider = LocalPatternProvider.current
    val context = LocalContext.current
    var patterns by remember { mutableStateOf<List<PatternItem>>(emptyList()) }
    val selectedPatterns by viewModel.selectedPatterns.collectAsState()

    LaunchedEffect(Unit) {
        patternProvider.fetchPatterns { loadedPatterns ->
            patterns = loadedPatterns.sortedBy { it.getLocalized("name") }
            Log.d(
                TAG,
                "Padrões carregados: ${patterns.map { it.id to it.getLocalized("name") }}"
            )
        }
    }

    // Marcações pelo id do padrão, no estado salvo da tela, que sobrevive à recriação da Activity.
    // O ViewModel as recebe nos pontos de saída, pela regra de selectionToSave.
    var checkedIds by rememberStepChecks(selectedPatterns.map { it.id })

    fun saveSelectionIfChanged() {
        selectionToSave(patterns, checkedIds, viewModel.selectedPatterns.value) { it.id }
            ?.let(viewModel::updateSelectedPatterns)
    }
    var searchText by rememberSaveable { mutableStateOf("") }
    val filteredIndices = remember(searchText, patterns) {
        patterns.mapIndexedNotNull { index, pattern ->
            if (pattern.getLocalized("name").contains(searchText, ignoreCase = true)) index else null
        }
    }
    val allChecked by viewModel.allPatternsChecked.collectAsState()

    // Voltar e Home da barra e Voltar do sistema: este passo vem logo depois do menu.
    fun leaveStep() {
        saveSelectionIfChanged()
        viewModel.setAllPatternsChecked(allChecked)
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
                            placeholder = { Text(stringResource(R.string.search_patterns)) },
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
                    val selected = patterns.filter { it.id in checkedIds }
                    IconButton(onClick = {
                        Log.d(
                            TAG,
                            "Botão Voltar clicado, padrões selecionados: ${selected.map { it.id to it.getLocalized("name") }}"
                        )
                        leaveStep()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        Log.d(
                            TAG,
                            "Botão Home clicado, padrões selecionados: ${selected.map { it.id to it.getLocalized("name") }}"
                        )
                        leaveStep()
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
                                context.getString(R.string.select_at_least_one_pattern),
                                Toast.LENGTH_SHORT
                            ).show()
                            Log.d(TAG, "Avançar sem seleção")
                            return@IconButton
                        }
                        viewModel.updateSelectedPatterns(selected)
                        viewModel.setAllPatternsChecked(allChecked)
                        Log.d(
                            TAG,
                            "Botão Avançar clicado, padrões selecionados: ${selected.map { it.id to it.getLocalized("name") }}"
                        )
                        onNextClick()
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.next),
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
                text = stringResource(R.string.select_the_chart_pattern),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredIndices) { index ->
                    val pattern = patterns[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = pattern.id in checkedIds,
                            onCheckedChange = { isChecked ->
                                checkedIds = if (isChecked) checkedIds + pattern.id else checkedIds - pattern.id
                                if (patterns.all { it.id in checkedIds }) {
                                    viewModel.setAllPatternsChecked(true)
                                } else if (patterns.none { it.id in checkedIds }) {
                                    viewModel.setAllPatternsChecked(false)
                                }
                                Log.d(TAG, "Checkbox alterado: ${pattern.id} - ${pattern.getLocalized("name")} = $isChecked")
                            }
                        )
                        Text(
                            text = pattern.getLocalized("name"),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        var imageUrl by remember { mutableStateOf<String?>(null) }
                        LaunchedEffect(pattern.id) {
                            imageUrl = loadImageUrlFromStorage(pattern.id)
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(imageUrl)
                                .crossfade(true)
                                .build(),
                            placeholder = painterResource(id = R.drawable.castical_64px),
                            contentDescription = stringResource(R.string.pattern_description),
                            modifier = Modifier
                                .size(64.dp)
                                .clickable {
                                    saveSelectionIfChanged()
                                    onNavigateToDetails(pattern.id)
                                }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.step_1_of_3))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Switch(
                    checked = allChecked,
                    onCheckedChange = { toggled ->
                        viewModel.setAllPatternsChecked(toggled)
                        val ids = patterns.map { it.id }
                        checkedIds = if (toggled) checkedIds + ids else checkedIds - ids.toSet()
                        Log.d(
                            TAG,
                            "Switch allChecked alterado: $toggled"
                        )
                    }
                )
                val selectedCount = patterns.count { it.id in checkedIds }
                Text(
                    stringResource(R.string.total_count, selectedCount, patterns.size)
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SelectChartPatternPreview() {
    ChartPatternTrackerTheme {
        CompositionLocalProvider(LocalPatternProvider provides MockPatternListProvider()) {
            SelectChartPatternScreen()
        }
    }
}