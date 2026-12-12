package br.com.rodorush.chartpatterntracker.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.lifecycle.compose.dropUnlessResumed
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
import br.com.rodorush.chartpatterntracker.ui.screen.RealTimeQuotesScreen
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

    // Os "voltar" das telas passam pelo dropUnlessResumed: o segundo toque de um toque duplo, ou
    // um Voltar durante a animação de saída, chega à tela que já está saindo e desempilharia também
    // a de baixo, deixando o NavHost vazio, com a tela em branco.
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Screen.Main.route) {
            MainScreen(
                onNavigateToSelectChartPattern = {
                    navController.navigate(Screen.SelectChartPattern.route)
                },
                onNavigateToRealTimeQuotes = {
                    navController.navigate(Screen.RealTimeQuotes.route)
                },
                onNavigateToSettings = {
                    navController.navigate(Screen.Settings.route)
                },
                onLogout = onLogout
            )
        }

        composable(Screen.SelectChartPattern.route) {
            // Usar a mesma instância do ScreeningViewModel
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            SelectChartPatternScreen(
                viewModel = screeningViewModel,
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                onNextClick = { navController.navigate(Screen.SelectAssets.route) },
                onNavigateToDetails = { patternId ->
                    navController.navigate(Screen.ChartPatternDetail.createRoute(patternId))
                },
                onNavigateToProfile = navigateToProfile
            )
        }

        composable(Screen.SelectAssets.route) {
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            CompositionLocalProvider(LocalAssetsProvider provides koinInject<AssetsProvider>()) {
                SelectAssetsScreen(
                    viewModel = screeningViewModel,
                    onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                    onNextClick = { navController.navigate(Screen.SelectTimeframes.route) },
                    onNavigateHome = { navController.popBackStack(Screen.Main.route, false) },
                    onChartClick = { ticker ->
                        navController.navigate(Screen.ChartDetail.createRoute(ticker, "1d", null, false))
                    },
                    onNavigateToProfile = navigateToProfile
                )
            }
        }

        composable(Screen.RealTimeQuotes.route) {
            CompositionLocalProvider(LocalAssetsProvider provides koinInject<AssetsProvider>()) {
                RealTimeQuotesScreen(
                    onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                    onRowClick = { ticker ->
                        navController.navigate(Screen.ChartDetail.createRoute(ticker, "1d", null, false))
                    },
                    onNavigateToProfile = navigateToProfile
                )
            }
        }

        composable(Screen.SelectTimeframes.route) {
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            SelectTimeframesScreen(
                viewModel = screeningViewModel,
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                onNextClick = { navController.navigate(Screen.ScreeningResults.route) },
                onNavigateHome = { navController.popBackStack(Screen.Main.route, false) },
                onNavigateToProfile = navigateToProfile
            )
        }

        composable(Screen.ScreeningResults.route) {
            val screeningViewModel: ScreeningViewModel = koinViewModel(
                viewModelStoreOwner = viewModelStoreOwner
            )
            ScreeningResultsScreen(
                viewModel = screeningViewModel,
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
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
                onNavigateBack = dropUnlessResumed { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ChartPatternDetail.route + "/{patternId}",
            arguments = listOf(navArgument("patternId") { type = NavType.StringType })
        ) { backStackEntry ->
            val patternId = backStackEntry.arguments?.getString("patternId") ?: ""
            ChartPatternDetailScreen(
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                patternId = patternId
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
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
                    navController.navigate(Screen.Main.route) {
                        popUpTo(Screen.Disclaimer.route) { inclusive = true }
                    }
                },
                onDecline = onLogout,
                onNavigateBack = dropUnlessResumed { navController.popBackStack() }
            )
        }

        composable(Screen.Profile.route) {
            ProfileScreen(
                onNavigateBack = dropUnlessResumed { navController.popBackStack() },
                // O aviso de risco volta sozinho no próximo cadastro, que ganha outro uid (NF-05).
                onAccountDeleted = onLogout
            )
        }
    }
}