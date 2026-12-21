package br.com.rodorush.chartpatterntracker.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import br.com.rodorush.chartpatterntracker.ui.screen.ChartDetailScreen
import br.com.rodorush.chartpatterntracker.ui.screen.ChartPatternDetailScreen
import br.com.rodorush.chartpatterntracker.ui.screen.DisclaimerScreen
import br.com.rodorush.chartpatterntracker.ui.screen.MainScreen
import br.com.rodorush.chartpatterntracker.ui.screen.ProfileScreen
import br.com.rodorush.chartpatterntracker.ui.screen.ScreeningResultsScreen
import br.com.rodorush.chartpatterntracker.ui.screen.SelectAssetsScreen
import br.com.rodorush.chartpatterntracker.ui.screen.SelectChartPatternScreen
import br.com.rodorush.chartpatterntracker.ui.screen.SelectTimeframesScreen
import br.com.rodorush.chartpatterntracker.ui.screen.SettingsScreen
import br.com.rodorush.chartpatterntracker.ui.screen.QuotesScreen
import br.com.rodorush.chartpatterntracker.util.AppPreferences
import br.com.rodorush.chartpatterntracker.util.LocalAssetsProvider
import br.com.rodorush.chartpatterntracker.util.LocalAuthProvider
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.AssetsProvider
import br.com.rodorush.chartpatterntracker.viewmodel.ScreeningViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit
) {
    // Obter o ViewModelStoreOwner da atividade
    val viewModelStoreOwner = LocalViewModelStoreOwner.current
        ?: throw IllegalStateException("No ViewModelStoreOwner available")

    // NF-05 + PROD-06: gate universal de primeiro uso — aceite do aviso de risco e dos
    // Termos/Política, uma vez por conta (AppPreferences.disclaimerAcceptedUids; cobre e-mail e Google).
    // Calculado uma vez: o aceite muda a preferência, mas não deve trocar o destino do NavHost vivo.
    val appPreferences = koinInject<AppPreferences>()
    val authProvider = LocalAuthProvider.current
    val startDestination = remember {
        if (appPreferences.needsDisclaimer(authProvider.currentUserId())) {
            Screen.Disclaimer.createRoute(readOnly = false)
        } else {
            Screen.Main.route
        }
    }

    // Perfil aberto pelo ícone da barra superior e por Configurações. O launchSingleTop evita
    // que um toque duplo empilhe dois Perfis.
    val navigateToProfile: () -> Unit = {
        navController.navigate(Screen.Profile.route) { launchSingleTop = true }
    }

    // Os voltar das telas passam pelo popBackStackFrom: no toque duplo, o segundo toque chega à
    // tela que já está saindo e desempilharia também a de baixo, deixando o NavHost vazio.
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Main.route) { backStackEntry ->
            // O launchSingleTop evita que um toque duplo num item empilhe duas telas iguais.
            MainScreen(
                onNavigateToSelectChartPattern = {
                    navController.navigate(Screen.SelectChartPattern.route) { launchSingleTop = true }
                },
                onNavigateToQuotes = {
                    navController.navigate(Screen.Quotes.route) { launchSingleTop = true }
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route) { launchSingleTop = true }
                },
                // O segundo toque de um toque duplo no aceite do aviso pode cair no Sair do menu
                // que está entrando, e encerraria a sessão recém-aberta.
                canLogout = backStackEntry::hasEntered,
                onLogout = onLogout
            )
        }

        composable(Screen.SelectChartPattern.route) { backStackEntry ->
            // Usar a mesma instância do ScreeningViewModel
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            SelectChartPatternScreen(
                viewModel = screeningViewModel,
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                onNextClick = { navController.navigate(Screen.SelectAssets.route) },
                onNavigateToDetails = { patternId ->
                    navController.navigate(Screen.ChartPatternDetail.createRoute(patternId))
                },
                onNavigateToProfile = navigateToProfile
            )
        }

        composable(Screen.SelectAssets.route) { backStackEntry ->
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            CompositionLocalProvider(LocalAssetsProvider provides koinInject<AssetsProvider>()) {
                SelectAssetsScreen(
                    viewModel = screeningViewModel,
                    onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                    onNextClick = { navController.navigate(Screen.SelectTimeframes.route) },
                    onNavigateHome = { navController.popBackStack(Screen.Main.route, false) },
                    onChartClick = { ticker ->
                        navController.navigate(Screen.ChartDetail.createRoute(ticker, "1d", null, false))
                    },
                    onNavigateToProfile = navigateToProfile
                )
            }
        }

        composable(Screen.Quotes.route) { backStackEntry ->
            CompositionLocalProvider(LocalAssetsProvider provides koinInject<AssetsProvider>()) {
                QuotesScreen(
                    onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                    onRowClick = { ticker ->
                        navController.navigate(Screen.ChartDetail.createRoute(ticker, "1d", null, false))
                    },
                    onNavigateToProfile = navigateToProfile
                )
            }
        }

        composable(Screen.SelectTimeframes.route) { backStackEntry ->
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            SelectTimeframesScreen(
                viewModel = screeningViewModel,
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                onNextClick = { navController.navigate(Screen.ScreeningResults.route) },
                onNavigateHome = { navController.popBackStack(Screen.Main.route, false) },
                onNavigateToProfile = navigateToProfile
            )
        }

        composable(Screen.ScreeningResults.route) { backStackEntry ->
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            ScreeningResultsScreen(
                viewModel = screeningViewModel,
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                onNavigateHome = { navController.popBackStack(Screen.Main.route, false) },
                onCardClick = { ticker, timeframe, patternId ->
                    navController.navigate(Screen.ChartDetail.createRoute(ticker, timeframe, patternId))
                },
                // Como o gráfico, o Perfil não cancela a varredura: na volta, a lista segue.
                onNavigateToProfile = navigateToProfile
            )
        }

        composable(
            Screen.ChartDetail.route + "/{ticker}/{timeframe}?patternId={patternId}&detectPatterns={detectPatterns}",
            arguments = listOf(
                navArgument("ticker") { type = NavType.StringType },
                navArgument("timeframe") { type = NavType.StringType },
                navArgument("patternId") { type = NavType.StringType; defaultValue = "" },
                navArgument("detectPatterns") {
                    type = NavType.BoolType
                    defaultValue = true
                }
            )
        ) { backStackEntry ->
            val ticker = backStackEntry.arguments?.getString("ticker") ?: ""
            val timeframe = backStackEntry.arguments?.getString("timeframe") ?: "1d"
            val patternId = backStackEntry.arguments?.getString("patternId")?.takeIf { it.isNotEmpty() }
            val detectPatterns = backStackEntry.arguments?.getBoolean("detectPatterns") ?: true
            ChartDetailScreen(
                ticker = ticker,
                timeframe = timeframe,
                patternId = patternId,
                detectPatterns = detectPatterns,
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) }
            )
        }

        composable(
            route = Screen.ChartPatternDetail.route + "/{patternId}",
            arguments = listOf(navArgument("patternId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patternId = backStackEntry.arguments?.getString("patternId") ?: ""
            ChartPatternDetailScreen(
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                patternId = patternId
            )
        }

        composable(Screen.Settings.route) { backStackEntry ->
            SettingsScreen(
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                onNavigateToProfile = navigateToProfile,
                onNavigateToDisclaimer = {
                    navController.navigate(Screen.Disclaimer.createRoute(readOnly = true))
                }
            )
        }

        composable(
            route = Screen.Disclaimer.route,
            arguments = listOf(
                navArgument("readOnly") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val readOnly = backStackEntry.arguments?.getBoolean("readOnly") ?: false
            DisclaimerScreen(
                readOnly = readOnly,
                onAccept = {
                    // Sem uid a sessão acabou, e o listener da MainActivity já leva ao login.
                    authProvider.currentUserId()?.let(appPreferences::acceptDisclaimer)
                    // O launchSingleTop descarta o segundo toque que chega antes de o menu cobrir o
                    // aviso: sem o aviso na pilha para o popUpTo, ele empilharia outro menu.
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Disclaimer.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onDecline = onLogout,
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) }
            )
        }

        composable(Screen.Profile.route) { backStackEntry ->
            ProfileScreen(
                onNavigateBack = { navController.popBackStackFrom(backStackEntry) },
                // O aviso de risco volta sozinho no próximo cadastro, que ganha outro uid (NF-05).
                onAccountDeleted = onLogout
            )
        }
    }
}

/**
 * Volta da tela [entry]: desempilha só se ela ainda está no topo da pilha.
 *
 * O segundo toque de um toque duplo no voltar chega à tela que já está saindo, com a animação em
 * curso, e um `popBackStack` puro tiraria também a tela de baixo, deixando o `NavHost` vazio, com
 * a tela em branco. A guarda pela entrada, e não pelo ciclo de vida, deixa passar o Voltar do
 * sistema que chega pelo `BackHandler` enquanto a tela ainda está entrando.
 *
 * @param entry a entrada da tela que pede a volta, recebida no bloco `composable` da rota.
 */
internal fun NavHostController.popBackStackFrom(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

/**
 * Diz se a tela desta entrada terminou de entrar: durante a transição, a entrada fica abaixo de
 * `RESUMED`.
 *
 * Serve ao botão que coincide com o da tela anterior, porque a tela que entra já recebe os toques, e
 * o segundo de um toque duplo cai nela. Não serve ao voltar das telas com `BackHandler`, que usam o
 * [popBackStackFrom].
 */
internal fun NavBackStackEntry.hasEntered(): Boolean =
    lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
