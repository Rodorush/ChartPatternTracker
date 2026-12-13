package br.com.rodorush.chartpatterntracker.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.model.PatternDisplayMode
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.util.LegalUrls
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider
import br.com.rodorush.chartpatterntracker.viewmodel.ChartViewModel
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    onNavigateToDisclaimer: () -> Unit = {}
) {
    val viewModel: ChartViewModel = koinViewModel()
    val currentSource by viewModel.currentSource.collectAsState()
    val displayMode by viewModel.patternDisplayMode.collectAsState()
    // A chave é segredo do usuário, como a senha: fora do estado salvo da Activity, volta vazia
    // depois do giro em tela grande.
    var apiKeyInput by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf(currentSource.javaClass.simpleName.removeSuffix("DataSource")) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    // Sem Scaffold, a tela aplica os insets ela mesma: com o edge-to-edge, o app desenha sob as
    // barras do sistema. O conteúdo passa da altura do celular, então a tela rola; quando cabe,
    // o Spacer com peso ainda leva o Voltar para o fim, porque a rolagem mantém a altura mínima.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 32.dp)
        )

        // Card: Exibição dos padrões (Switch)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.pattern_display_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Divider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = stringResource(R.string.pattern_display_only_recent))
                    Switch(
                        checked = displayMode == PatternDisplayMode.ONLY_RECENT,
                        onCheckedChange = { checked ->
                            viewModel.setPatternDisplayMode(
                                if (checked) PatternDisplayMode.ONLY_RECENT else PatternDisplayMode.ALL
                            )
                        },
                        colors = SwitchDefaults.colors()
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            TextField(
                value = selectedSource,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.data_source)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                listOf("Brapi", "Mock", "AlphaVantage").forEach { source ->
                    DropdownMenuItem(
                        text = { Text(source) },
                        onClick = {
                            selectedSource = source
                            viewModel.setDataSource(source)
                            expanded = false
                        }
                    )
                }
            }
        }

        if (currentSource.requiresApiKey()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text(stringResource(R.string.api_key)) },
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.setApiKey(apiKeyInput) },
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .align(Alignment.CenterVertically)
                ) {
                    Text(stringResource(R.string.apply))
                }
            }
        }

        // Card: Conta — abre o Perfil (gestão de conta: NF-03b/c/d/e)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.account_section_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Divider()
                Button(
                    onClick = onNavigateToProfile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.profile))
                }
            }
        }

        // Card: Aviso de risco — abre o disclaimer em modo leitura (NF-05)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.disclaimer_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Divider()
                Button(
                    onClick = onNavigateToDisclaimer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.disclaimer_settings_entry))
                }
            }
        }

        // Card: Documentos legais — Política de Privacidade e Termos de Uso (PROD-06)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.legal_documents_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Divider()
                Button(
                    onClick = { uriHandler.openUri(LegalUrls.PRIVACY) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.privacy_policy))
                }
                Button(
                    onClick = { uriHandler.openUri(LegalUrls.TERMS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.terms_of_use))
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onNavigateBack,
            modifier = Modifier
                .align(Alignment.End)
                .padding(bottom = 32.dp)
        ) {
            Text(stringResource(R.string.back))
        }
    }
}

@Composable
@Preview(showBackground = true)
fun SettingsScreenPreview() {
    AuthProviderWrapper(authProvider = MockAuthProvider(email = "preview@example.com")) {
        SettingsScreen(onNavigateBack = {}, onNavigateToProfile = {})
    }
}
