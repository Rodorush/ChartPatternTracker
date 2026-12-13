package br.com.rodorush.chartpatterntracker.navigation

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [popBackStackFrom] num `NavHost` de duas telas, a de cima com `BackHandler`, como os passos, os
 * resultados e o gráfico: o Voltar do sistema chega à tela enquanto ela ainda entra e precisa
 * desempilhar, e o segundo voltar da tela que já saiu não pode esvaziar a pilha.
 */
@RunWith(AndroidJUnit4::class)
class PopBackStackFromTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var navController: NavHostController
    private lateinit var dispatcher: OnBackPressedDispatcher

    private fun setNavHost() {
        rule.setContent {
            navController = rememberNavController()
            dispatcher = requireNotNull(LocalOnBackPressedDispatcherOwner.current)
                .onBackPressedDispatcher
            NavHost(navController = navController, startDestination = BAIXO) {
                composable(BAIXO) { Text(BAIXO) }
                composable(CIMA) { entry ->
                    BackHandler { navController.popBackStackFrom(entry) }
                    Text(CIMA)
                }
            }
        }
    }

    @Test
    fun voltarDoSistemaDuranteAEntradaDesempilha() {
        setNavHost()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { navController.navigate(CIMA) }
        // Alguns quadros compõem a tela que entra e registram o BackHandler dela, sem terminar a
        // transição de entrada.
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        rule.runOnUiThread {
            val entrando = requireNotNull(navController.currentBackStackEntry)
            assertEquals(CIMA, entrando.destination.route)
            assertNotEquals(Lifecycle.State.RESUMED, entrando.lifecycle.currentState)
            dispatcher.onBackPressed()
        }
        rule.mainClock.autoAdvance = true
        rule.runOnIdle {
            assertEquals(BAIXO, navController.currentDestination?.route)
            assertNull(navController.previousBackStackEntry)
        }
    }

    @Test
    fun segundoVoltarDaTelaQueSaiuNaoEsvaziaAPilha() {
        setNavHost()
        rule.runOnUiThread { navController.navigate(CIMA) }
        rule.waitForIdle()
        rule.runOnUiThread {
            val cima = requireNotNull(navController.currentBackStackEntry)
            navController.popBackStackFrom(cima)
            navController.popBackStackFrom(cima)
        }
        rule.runOnIdle {
            assertEquals(BAIXO, navController.currentDestination?.route)
            assertNull(navController.previousBackStackEntry)
        }
    }

    private companion object {
        const val BAIXO = "baixo"
        const val CIMA = "cima"
    }
}
