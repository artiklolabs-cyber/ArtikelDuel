package com.artikelduel.integration

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.room.Room
import com.artikelduel.data.DuelDatabase
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.GermanNounPack
import com.artikelduel.domain.ContentPack
import com.artikelduel.domain.DuelLaunchRequest
import com.artikelduel.ui.DuelRoute
import com.artikelduel.ui.DuelTheme
import com.artikelduel.ui.DuelViewModel

/**
 * The ONLY class the host app needs to know. Create once (Application / DI singleton).
 * Pass a different [ContentPack] to change the game's content.
 */
class DuelModule(context: Context, pack: ContentPack? = null) {
    private val db = Room.databaseBuilder(context.applicationContext, DuelDatabase::class.java, "artikel_duel.db").build()
    val repository = DuelRepository(db, pack ?: GermanNounPack(db.nounDao()))

    fun viewModelFactory(request: DuelLaunchRequest? = null) = viewModelFactory {
        initializer { DuelViewModel(repository, request) }
    }
}

object DuelEventRoute {
    const val BASE = "event/duel"
    const val PATTERN = "$BASE?modifier={modifier}&category={category}&level={level}&auto={auto}"

    /** Build a route for the Event button, e.g. DuelEventRoute.of("blitz", autoStart = true). */
    fun of(modifierId: String? = null, category: String? = null, level: String? = null, autoStart: Boolean = false) =
        "$BASE?modifier=${modifierId.orEmpty()}&category=${category.orEmpty()}&level=${level.orEmpty()}&auto=$autoStart"
}

/** Register inside the host app's NavHost: `duelEventGraph(module) { navController.popBackStack() }` */
fun NavGraphBuilder.duelEventGraph(module: DuelModule, onExit: () -> Unit) {
    composable(
        DuelEventRoute.PATTERN,
        arguments = listOf("modifier", "category", "level", "auto").map {
            navArgument(it) { type = NavType.StringType; defaultValue = "" }
        },
    ) { entry ->
        fun arg(k: String) = entry.arguments?.getString(k).orEmpty().ifBlank { null }
        val request = DuelLaunchRequest(arg("modifier"), arg("category"), arg("level"), autoStart = arg("auto") == "true")
        val vm: DuelViewModel = viewModel(factory = module.viewModelFactory(request))
        DuelTheme { DuelRoute(vm, onExit) }
    }
}

/** Standalone prototype: call from MainActivity.setContent { StandaloneDuel(module) } */
@Composable
fun StandaloneDuel(module: DuelModule, onExit: () -> Unit = {}) {
    val vm: DuelViewModel = viewModel(factory = module.viewModelFactory())
    DuelTheme { DuelRoute(vm, onExit) }
}
