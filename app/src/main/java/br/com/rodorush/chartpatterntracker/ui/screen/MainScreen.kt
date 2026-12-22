package br.com.rodorush.chartpatterntracker.ui.screen

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.rodorush.chartpatterntracker.R
import br.com.rodorush.chartpatterntracker.ui.component.AuthProviderWrapper
import br.com.rodorush.chartpatterntracker.ui.theme.ChartPatternTrackerTheme
import br.com.rodorush.chartpatterntracker.util.provider.mock.MockAuthProvider

/**
 * Menu principal.
 *
 * @param canLogout consultado a cada toque no Sair; `false` descarta o toque, sem o aviso de saída.
 */
@Composable
fun MainScreen(
    onNavigateToSelectChartPattern: () -> Unit,
    onNavigateToQuotes: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    canLogout: () -> Boolean = { true },
    onLogout: () -> Unit
) {
    val context = LocalContext.current

    // Sem Scaffold, a tela aplica os insets ela mesma: com o edge-to-edge, o app desenha sob as
    // barras do sistema. O fundo continua sob elas, só o conteúdo recua, e a rolagem alcança o
    // Sair em tela baixa.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(modifier = Modifier.height(100.dp))
        Text(
            text = stringResource(R.string.app_name),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.main_menu),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(20.dp))
        ButtonMenuItem(
            R.string.pattern_tracker,
            onClick = onNavigateToSelectChartPattern
        )
        ButtonMenuItem(R.string.quotes, onClick = onNavigateToQuotes)
        ButtonMenuItem(R.string.settings, onClick = onNavigateToSettings)
        Spacer(modifier = Modifier.height(20.dp))
        TextButton(onClick = {
            if (!canLogout()) return@TextButton
            // O signOut fica com a MainActivity, depois do portão de saída: chamado aqui antes,
            // o AuthStateListener poderia tratar o Sair como sessão encerrada fora do app.
            Toast.makeText(context,
                context.getString(R.string.logout_success), Toast.LENGTH_SHORT).show()
            onLogout()
        }) {
            Text(text = stringResource(R.string.logout))
            Icon(imageVector = Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
        }
    }
}

@Composable
fun ButtonMenuItem(
    texResId: Int,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .padding(vertical = 8.dp)
    ) {
        Text(text = stringResource(texResId))
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    ChartPatternTrackerTheme {
        AuthProviderWrapper(authProvider = MockAuthProvider()) {
            ChartPatternTrackerTheme {
                MainScreen(
                    onNavigateToSelectChartPattern = {},
                    onNavigateToQuotes = {},
                    onLogout = {})
            }
        }
    }
}