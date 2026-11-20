package com.artikelduel.integration

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import com.artikelduel.battle.BattleRoute
import com.artikelduel.battle.BattleViewModel
import com.artikelduel.battle.SpriteCatalog
import com.artikelduel.battle.SpriteResolver
import com.artikelduel.data.CharacterRepository
import com.artikelduel.data.DuelDatabase
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.GermanNounPack
import com.artikelduel.data.MIGRATION_1_2
import com.artikelduel.domain.*
import com.artikelduel.feedback.SpeechHelper
import com.artikelduel.shop.CharacterShopScreen
import com.artikelduel.shop.CharacterShopViewModel
import com.artikelduel.ui.DuelColors
import com.artikelduel.ui.DuelTheme
import com.artikelduel.ui.LobbyScreen
import com.artikelduel.ui.LobbyViewModel
import java.time.LocalDate
import java.util.Locale

/**
 * The ONLY class the host app needs to know. Create once (Application / DI singleton).
 * Pass a different [ContentPack] to change the content (e.g. English grammar).
 * Hero progression (coins, unlocks, Lv 1..5, equipped hero) is persisted in Room via [characters].
 */
class DuelModule(context: Context, pack: ContentPack? = null) {
    private val appContext = context.applicationContext
    private val db = Room.databaseBuilder(appContext, DuelDatabase::class.java, "artikel_duel.db")
        .addMigrations(MIGRATION_1_2)
        .build()
    val repository = DuelRepository(db, pack ?: GermanNounPack(db.nounDao()))
    val characters = CharacterRepository(db)
    private val catalog = SpriteCatalog(SpriteResolver(appContext))

    fun lobbyFactory(request: DuelLaunchRequest? = null) =
        viewModelFactory { initializer { LobbyViewModel(repository, request) } }

    fun shopFactory() =
        viewModelFactory { initializer { CharacterShopViewModel(repository, characters, catalog) } }

    fun battleFactory(config: DuelConfig, characterId: String? = null, onFinished: (DuelResult) -> Unit = {}) =
        viewModelFactory {
            initializer {
                BattleViewModel(
                    repository, config, characterId, catalog, characters,
                    SpeechHelper(appContext, Locale.forLanguageTag(repository.pack.speechLocale)),
                    onFinished,
                )
            }
        }
}

/** Routes. The lobby route keeps its Step-0 shape, so existing Event buttons keep working. */
object DuelEventRoute {
    const val BASE = "event/duel"
    const val PATTERN = "$BASE?modifier={modifier}&category={category}&level={level}&auto={auto}&event={event}&title={title}"
    const val SHOP = "$BASE/shop"
    const val BATTLE_PATTERN = "$BASE/battle?enemy={enemy}&modifier={modifier}&category={category}&level={level}&event={event}&character={character}"
    private val lobbyArgs = listOf("modifier", "category", "level", "auto", "event", "title")
    private val battleArgs = listOf("enemy", "modifier", "category", "level", "event", "character")
    internal fun lobbyArgNames() = lobbyArgs
    internal fun battleArgNames() = battleArgs
    private fun enc(v: String?) = Uri.encode(v.orEmpty())

    /** Event button -> lobby (optionally prefilled / auto-starting). */
    fun of(
        modifierId: String? = null, category: String? = null, level: String? = null, autoStart: Boolean = false,
        eventId: String? = null, eventTitle: String? = null,
    ) = "$BASE?modifier=${enc(modifierId)}&category=${enc(category)}&level=${enc(level)}" +
        "&auto=$autoStart&event=${enc(eventId)}&title=${enc(eventTitle)}"

    /** Straight into the landscape arena (journey levels, missions, PvP will call this). */
    fun battle(config: DuelConfig, characterId: String? = null) =
        "$BASE/battle?enemy=${enc(config.enemy.id)}&modifier=${enc(config.modifier.id)}&category=${enc(config.category)}" +
            "&level=${enc(config.level)}&event=${enc(config.eventId)}&character=${enc(characterId)}"
}

/**
 * Register inside the host NavHost:
 *   duelEventGraph(module, navController, onResult = { award(it) }) { navController.popBackStack() }
 * onResult fires once per finished duel (after Room is updated); DuelResult carries eventId + modifierId.
 */
fun NavGraphBuilder.duelEventGraph(
    module: DuelModule,
    nav: NavController,
    onResult: (DuelResult) -> Unit = {},
    onExit: () -> Unit,
) {
    composable(
        DuelEventRoute.PATTERN,
        arguments = DuelEventRoute.lobbyArgNames().map { navArgument(it) { type = NavType.StringType; defaultValue = "" } },
    ) { entry ->
        fun arg(k: String) = entry.arguments?.getString(k).orEmpty().ifBlank { null }
        val request = DuelLaunchRequest(
            modifierId = arg("modifier"), category = arg("category"), level = arg("level"),
            autoStart = arg("auto") == "true", eventId = arg("event"), eventTitle = arg("title"),
        )
        val vm: LobbyViewModel = viewModel(factory = module.lobbyFactory(request))
        val ui by vm.ui.collectAsStateWithLifecycle()
        LaunchedEffect(vm) { if (vm.consumeAutoStart()) nav.navigate(DuelEventRoute.battle(vm.config())) }
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().systemBarsPadding()) {
                    LobbyScreen(
                        ui, vm, onStart = { cfg -> nav.navigate(DuelEventRoute.battle(cfg)) }, onExit = onExit,
                        onOpenShop = { nav.navigate(DuelEventRoute.SHOP) },
                    )
                }
            }
        }
    }

    composable(DuelEventRoute.SHOP) {
        val vm: CharacterShopViewModel = viewModel(factory = module.shopFactory())
        val ui by vm.ui.collectAsStateWithLifecycle()
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().systemBarsPadding()) {
                    CharacterShopScreen(ui, vm, onBack = { nav.popBackStack() })
                }
            }
        }
    }

    composable(
        DuelEventRoute.BATTLE_PATTERN,
        arguments = DuelEventRoute.battleArgNames().map { navArgument(it) { type = NavType.StringType; defaultValue = "" } },
    ) { entry ->
        fun arg(k: String) = entry.arguments?.getString(k).orEmpty().ifBlank { null }
        val modifier = DuelModifier.byId(arg("modifier")) ?: DuelModifier.Standard
        val config = DuelConfig(
            enemy = Enemy.byId(arg("enemy")) ?: Enemy.ArtikelScout, modifier = modifier,
            category = arg("category"), level = arg("level"),
            seed = if (modifier.id == DuelModifier.DailyChallenge.id) LocalDate.now().toEpochDay() else null,
            eventId = arg("event"),
        )
        val vm: BattleViewModel = viewModel(factory = module.battleFactory(config, arg("character"), onResult))
        DuelTheme { BattleRoute(vm, onExit = { nav.popBackStack() }) }
    }
}

/** Standalone prototype: setContent { StandaloneDuel(module) } */
@Composable
fun StandaloneDuel(module: DuelModule, onExit: () -> Unit = {}) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = DuelEventRoute.PATTERN) { duelEventGraph(module, nav, onExit = onExit) }
}
