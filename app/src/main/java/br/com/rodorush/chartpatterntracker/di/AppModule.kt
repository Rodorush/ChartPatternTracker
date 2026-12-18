package br.com.rodorush.chartpatterntracker.di

import android.content.Context
import android.content.SharedPreferences
import androidx.room.Room
import br.com.rodorush.chartpatterntracker.model.AppDatabase
import br.com.rodorush.chartpatterntracker.model.CandlestickDao
import br.com.rodorush.chartpatterntracker.model.CandlestickRepository
import br.com.rodorush.chartpatterntracker.model.FirestoreService
import br.com.rodorush.chartpatterntracker.util.AppPreferences
import br.com.rodorush.chartpatterntracker.util.provider.AssetListCache
import br.com.rodorush.chartpatterntracker.util.provider.FirebaseAssetsProvider
import br.com.rodorush.chartpatterntracker.util.provider.interfaces.AssetsProvider
import br.com.rodorush.chartpatterntracker.viewmodel.ChartViewModel
import br.com.rodorush.chartpatterntracker.viewmodel.ScreeningViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module
import java.io.File

val appModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            AppDatabase::class.java,
            "chart_pattern_db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    single { get<AppDatabase>().candlestickDao() }

    single { FirestoreService() }

    single { CandlestickRepository(get<CandlestickDao>(), get<FirestoreService>()) }

    single<SharedPreferences> {
        androidContext().getSharedPreferences(AppPreferences.FILE_NAME, Context.MODE_PRIVATE)
    }

    single { AppPreferences(get<SharedPreferences>()) }

    single<AssetsProvider> {
        FirebaseAssetsProvider(AssetListCache(File(androidContext().filesDir, "brapi_quote_list.json")))
    }

    viewModel {
        ChartViewModel(
            preferences = get<SharedPreferences>(),
            repository = get<CandlestickRepository>()
        )
    }

    viewModel {
        ScreeningViewModel(chartViewModel = get<ChartViewModel>())
    }
}