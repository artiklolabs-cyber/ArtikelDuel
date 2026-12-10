package com.artikelduel.integration

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
import com.artikelduel.battle.BattlePrefs
import com.artikelduel.battle.BattleViewModel
import com.artikelduel.battle.HeroPackStore
import com.artikelduel.battle.SpriteCatalog
import com.artikelduel.battle.SpriteResolver
import com.artikelduel.data.CharacterRepository
import com.artikelduel.data.DuelDatabase
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.GermanNounPack
import com.artikelduel.data.JourneyRepository
import com.artikelduel.data.MIGRATION_1_2
import com.artikelduel.data.MIGRATION_2_3
import com.artikelduel.data.MIGRATION_3_4
import com.artikelduel.data.MIGRATION_4_5
import com.artikelduel.data.MIGRATION_5_6
import com.artikelduel.data.AbilityRepository
import com.artikelduel.store.PlayStoreBillingPlaceholder
import com.artikelduel.store.PurchaseGateway
import com.artikelduel.store.StoreRepository
import com.artikelduel.store.StoreScreen
import com.artikelduel.store.StoreViewModel
import com.artikelduel.data.SheetSyncRepository
import com.artikelduel.domain.*
import com.artikelduel.feedback.SpeechHelper
import com.artikelduel.journey.JourneyMapScreen
import com.artikelduel.journey.JourneyMapViewModel
import com.artikelduel.missions.MissionRepository
import com.artikelduel.missions.MissionTracker
import com.artikelduel.missions.MissionsScreen
import com.artikelduel.missions.MissionsViewModel
import com.artikelduel.pvp.FirebasePvpPlaceholder
import com.artikelduel.pvp.WeekendPvpGateway
import com.artikelduel.shop.CharacterShopScreen
import com.artikelduel.shop.CharacterShopViewModel
import com.artikelduel.ui.DuelColors
import com.artikelduel.ui.DuelTheme
import com.artikelduel.ui.LobbyScreen
import com.artikelduel.ui.LobbyViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * The ONLY class the host app needs to know. Create once (Application / DI singleton).
 * Pass a different [ContentPack] to change the content (e.g. English grammar).
 * Hero progression (coins, unlocks, Lv 1..5, equipped hero) is persisted in Room via [characters].
 * Words come from the Google Sheet: [sync] caches them in Room (offline-first) and auto-syncs on launch;
 * [journey] holds the map stages and 3-star progress.
 */
class DuelModule(context: Context, pack: ContentPack? = null) {
    private val appContext = context.applicationContext
    private val db = Room.databaseBuilder(appContext, DuelDatabase::class.java, "artikel_duel.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
        .build()
    val sync = SheetSyncRepository(appContext, db)
    val repository = DuelRepository(db, pack ?: GermanNounPack(db.nounDao(), sync::ensureSeeded))
    val characters = CharacterRepository(db)
    val journey = JourneyRepository(db)
    val abilities = AbilityRepository(db)
    val storeRepository = StoreRepository(db)
    /** Real-money purchases: swap this placeholder for the Google Play Billing gateway later. */
    val billing: PurchaseGateway = PlayStoreBillingPlaceholder()
    private val battlePrefs = BattlePrefs(appContext)         // sound + auto-read, shared by lobby settings and battle
    private val heroPacks = HeroPackStore(appContext)            // downloadable hero animations (Heroes page)
    private val catalog = SpriteCatalog(SpriteResolver(appContext), heroPacks)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Daily / Weekly missions, coins + Event Tickets (Room). [missions] is the gameplay hook used by the battle. */
    val missionRepository = MissionRepository(db)
    val missions = MissionTracker(missionRepository, scope)

    /** Weekend PvP seam: swap [FirebasePvpPlaceholder] for the real Firebase gateway in the PvP step. */
    val pvp: WeekendPvpGateway = FirebasePvpPlaceholder()

    init {
        // On launch: seed from the bundled CSV if needed, then refresh from the sheet in the background (throttled).
        scope.launch { sync.autoSync() }
        scope.launch { missionRepository.ensureCurrent() }          // create / roll over missions
    }

    fun lobbyFactory(request: DuelLaunchRequest? = null) =
        viewModelFactory {
            initializer { LobbyViewModel(repository, request, battlePrefs, journey = journey, missions = missionRepository, pvp = pvp, store = storeRepository) }
        }

    fun missionsFactory() =
        viewModelFactory { initializer { MissionsViewModel(missionRepository, pvp) } }

    fun storeFactory() =
        viewModelFactory { initializer { StoreViewModel(repository, abilities, storeRepository, billing) } }

    fun shopFactory() =
        viewModelFactory { initializer { CharacterShopViewModel(repository, characters, catalog, abilities, heroPacks) } }

    fun journeyFactory() =
        viewModelFactory { initializer { JourneyMapViewModel(repository, journey, sync) } }

    fun battleFactory(config: DuelConfig, characterId: String? = null, onFinished: (DuelResult) -> Unit = {}) =
        viewModelFactory {
            initializer {
                BattleViewModel(
                    repository, config, characterId, catalog, characters, journey,
                    SpeechHelper(appContext, Locale.forLanguageTag(repository.pack.speechLocale)),
                    battlePrefs,
                    onFinished,
                    missions,
                    abilities,
                )
            }
        }
}

/** Routes. The lobby route keeps its Step-0 shape, so existing Event buttons keep working. */
object DuelEventRoute {
    const val BASE = "event/duel"
    const val PATTERN = "$BASE?modifier={modifier}&category={category}&level={level}&auto={auto}&event={event}&title={title}"
    const val SHOP = "$BASE/shop"
    const val STORE = "$BASE/store"
    const val JOURNEY = "$BASE/journey"
    const val MISSIONS = "$BASE/missions"
    const val BATTLE_PATTERN = "$BASE/battle?enemy={enemy}&modifier={modifier}&category={category}&level={level}&event={event}&character={character}" +
        "&journey={journey}&ehp={ehp}&esh={esh}&eatk={eatk}&erew={erew}&mindeck={mindeck}&part={part}&parts={parts}"
    private val lobbyArgs = listOf("modifier", "category", "level", "auto", "event", "title")
    private val battleArgs = listOf(
        "enemy", "modifier", "category", "level", "event", "character",
        "journey", "ehp", "esh", "eatk", "erew", "mindeck", "part", "parts",     // Journey stage: node id + scaled enemy stats + deck top-up
    )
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
            "&level=${enc(config.level)}&event=${enc(config.eventId)}&character=${enc(characterId)}" +
            "&journey=${enc(config.journeyNodeId)}&ehp=${config.enemy.maxHp}&esh=${config.enemy.maxShield}" +
            "&eatk=${config.enemy.attack}&erew=${config.enemy.reward}&mindeck=${config.minDeckSize}&part=${config.part}&parts=${config.parts}"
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
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    LobbyScreen(
                        ui, vm, onStart = { cfg -> nav.navigate(DuelEventRoute.battle(cfg)) }, onExit = onExit,
                        onOpenShop = { nav.navigate(DuelEventRoute.SHOP) },
                        onOpenStore = { nav.navigate(DuelEventRoute.STORE) },
                        onOpenJourney = { nav.navigate(DuelEventRoute.JOURNEY) },
                        onOpenMissions = { nav.navigate(DuelEventRoute.MISSIONS) },
                    )
                }
            }
        }
    }

    composable(DuelEventRoute.JOURNEY) {
        val vm: JourneyMapViewModel = viewModel(factory = module.journeyFactory())
        val ui by vm.ui.collectAsStateWithLifecycle()
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    JourneyMapScreen(
                        ui, vm, onStart = { cfg -> nav.navigate(DuelEventRoute.battle(cfg)) },
                        onBack = { nav.popBackStack() },
                    )
                }
            }
        }
    }

    composable(DuelEventRoute.MISSIONS) {
        val vm: MissionsViewModel = viewModel(factory = module.missionsFactory())
        val ui by vm.ui.collectAsStateWithLifecycle()
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    MissionsScreen(ui, vm, onBack = { nav.popBackStack() })
                }
            }
        }
    }

    composable(DuelEventRoute.STORE) {
        val vm: StoreViewModel = viewModel(factory = module.storeFactory())
        val ui by vm.ui.collectAsStateWithLifecycle()
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    StoreScreen(ui, vm, onBack = { nav.popBackStack() })
                }
            }
        }
    }

    composable(DuelEventRoute.SHOP) {
        val vm: CharacterShopViewModel = viewModel(factory = module.shopFactory())
        val ui by vm.ui.collectAsStateWithLifecycle()
        DuelTheme {
            Surface(Modifier.fillMaxSize(), color = DuelColors.Bg, contentColor = DuelColors.Text) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().safeDrawingPadding()) {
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
        // Journey stages pass scaled enemy stats; the enemy id still selects the sprites.
        val baseEnemy = Enemy.byId(arg("enemy")) ?: Enemy.ArtikelScout
        val enemy = baseEnemy.copy(
            maxHp = arg("ehp")?.toIntOrNull() ?: baseEnemy.maxHp,
            maxShield = arg("esh")?.toIntOrNull() ?: baseEnemy.maxShield,
            attack = arg("eatk")?.toIntOrNull() ?: baseEnemy.attack,
            reward = arg("erew")?.toIntOrNull() ?: baseEnemy.reward,
        )
        val config = DuelConfig(
            enemy = enemy, modifier = modifier,
            category = arg("category"), level = arg("level"),
            seed = if (modifier.id == DuelModifier.DailyChallenge.id) LocalDate.now().toEpochDay() else null,
            eventId = arg("event"),
            journeyNodeId = arg("journey"), minDeckSize = arg("mindeck")?.toIntOrNull() ?: 0,
            part = arg("part")?.toIntOrNull() ?: 0, parts = arg("parts")?.toIntOrNull() ?: 1,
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
