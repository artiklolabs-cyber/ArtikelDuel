package com.artikelduel.battle

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.artikelduel.domain.CharacterRules
import com.artikelduel.domain.Enemy

enum class SpritePose { Idle, Attack, Hurt }

/** Which side of the arena a fighter / effect belongs to. */
enum class Side { Player, Enemy }

/**
 * Geometry shared by EVERY baked sprite frame (see tools/bake_sprites.py).
 * All frames of all fighters live on one canvas, feet-anchored and ground-aligned, so swapping
 * idle/attack/hurt never makes a fighter jump or change size.
 *  - Player frames face right: feet at [FOOT_FRAC] from the left edge.
 *  - Enemy/boss frames face left: feet at 1 - [FOOT_FRAC].
 */
object SpriteMetrics {
    const val ASPECT = 2.1543624f        // canvas width / height
    const val FOOT_FRAC = 0.40948228f    // feet x as fraction of canvas width (player; mirrored for enemies)
    const val GROUND_FRAC = 0.97651005f  // ground line y as fraction of canvas height
    const val CHAR_FRAC = 0.93959737f    // idle body height as fraction of canvas height
}

/** Drawable ids for one fighter's poses. 0 = not linked yet -> UI draws a placeholder silhouette. */
data class CharacterSpriteSet(
    @DrawableRes val idleRes: Int = 0,
    @DrawableRes val attackRes: Int = 0,
    @DrawableRes val hurtRes: Int = 0,
    /** Frame-by-frame sheets (battle arena only). null = this hero uses the three static poses. */
    val anim: HeroAnimSet? = null,
    /** Static idle on the shared canvas from a downloaded pack (hero card only). null = use [idleRes]. */
    val portraitFile: java.io.File? = null,
) {
    /** Falls back to idle when a pose is missing, and to 0 (placeholder) when idle is missing too. */
    @DrawableRes
    fun resFor(pose: SpritePose): Int {
        val r = when (pose) {
            SpritePose.Idle -> idleRes
            SpritePose.Attack -> attackRes
            SpritePose.Hurt -> hurtRes
        }
        return if (r != 0) r else idleRes
    }
}

/** A playable hero (art + accent). Ownership / level live in Room (CharacterRepository); [price] is the Lv 1 unlock cost. */
data class CharacterAsset(
    val id: String,
    val displayName: String,
    val sprites: CharacterSpriteSet,
    val accent: Color,
    val unlocked: Boolean = true,
    val price: Int = 0,
) {
    companion object {
        val Placeholder = CharacterAsset("placeholder", "Hero", CharacterSpriteSet(), Color(0xFFF59E3D))
    }
}

/** An enemy or boss. Bosses are drawn larger via [scale]. */
data class EnemyAsset(
    val id: String,
    val displayName: String,
    val sprites: CharacterSpriteSet,
    val accent: Color,
    val isBoss: Boolean,
    val scale: Float = if (isBoss) 1.12f else 1f,
    /** Horizontal nudge of the whole sprite as a fraction of screen width (+ = right). Keeps wide poses out of the center card. */
    val shiftXFrac: Float = 0f,
) {
    companion object {
        val Placeholder = EnemyAsset("placeholder", "Enemy", CharacterSpriteSet(), Color(0xFFFF6B63), isBoss = false)
    }
}

/** Resolves drawables by NAME, so the project compiles before every sprite is added to res/. */
class SpriteResolver(context: Context) {
    private val res = context.applicationContext.resources
    private val pkg = context.applicationContext.packageName

    @DrawableRes
    @Suppress("DiscouragedApi")
    fun id(name: String): Int = res.getIdentifier(name, "drawable", pkg)

    fun set(prefix: String) = CharacterSpriteSet(id("${prefix}_idle"), id("${prefix}_attack"), id("${prefix}_hurt"))
}

/** Maps game data to sprite assets. Add a hero/enemy = add 3 drawables + one line here. */
class SpriteCatalog(private val resolver: SpriteResolver, private val packs: HeroPackStore? = null) {

    /** Every hero. Animations / portraits of downloaded packs are looked up on each access, so a fresh download shows up at once. */
    val characters: List<CharacterAsset> get() = base.map(::withPack)

    private fun withPack(a: CharacterAsset): CharacterAsset =
        a.copy(sprites = a.sprites.copy(anim = HeroAnimCatalog.forHero(a.id, resolver, packs), portraitFile = packs?.portraitFile(a.id)))

    private val base: List<CharacterAsset> = listOf(
        hero("obsidian_blade", "Obsidian Blade", 0xFFE88D2A),
        hero("shadow_striker", "Shadow Striker", 0xFFF59E3D),
        hero("ember_weaver", "Ember Weaver", 0xFFFF7043),
        hero("iron_vanguard", "Iron Vanguard", 0xFFC9BFB6),
        hero("sunforge_alchemist", "Sunforge Alchemist", 0xFFF7CC4A),
        hero("rune_monk", "Rune Monk", 0xFFFFB347),
        hero("cinder_archer", "Cinder Archer", 0xFFFF8A3D),
        hero("dusk_halberdier", "Dusk Halberdier", 0xFFE6A15C),
        hero("storm_lancer", "Storm Lancer", 0xFFFFC857),
        hero("chronos_scholar", "Chronos Scholar", 0xFFFFD27A),
        // premium prestige heroes (still coin-unlockable for now; see CharacterRules.ROSTER)
        hero("sovereign_solblade", "Sovereign Solblade", 0xFFFFD84D),
        hero("astral_lexicon_archon", "Astral Lexicon-Archon", 0xFFFFE08A),
        hero("mythic_valkyrie_vanguard", "Mythic Valkyrie-Vanguard", 0xFFFFC233),
    )

    fun character(id: String?): CharacterAsset =
        withPack(base.firstOrNull { it.id == id && it.unlocked } ?: base.first())

    private val enemyAccent = mapOf(
        "artikel_scout" to 0xFFE0524C, "gender_trickster" to 0xFFF77AA3, "kasus_warden" to 0xFFB08D57,
        "tempo_duelist" to 0xFFFF6B63, "syntax_stalker" to 0xFFB57CFF,
        "der_grammatik_meister" to 0xFFFF5A36, "die_ausnahmen_hexe" to 0xFF8E5CFF, "das_chaos_konstrukt" to 0xFFFF8A3D,
        "deklination_shade" to 0xFFA06BFF, "kasus_brute" to 0xFFB08D57, "konjunktion_sentinel" to 0xFFE0524C,
        "plural_swarm_mage" to 0xFFB57CFF, "praeposition_raider" to 0xFF9B6BFF,
        "silben_spaeher" to 0xFFB57CFF, "asche_bogenschuetze" to 0xFFFF8A3D, "endung_hexe" to 0xFFE8365D, "plural_waechter" to 0xFFC9BFB6,
        "umlaut_greif" to 0xFFFF6B3A, "schatten_schreiber" to 0xFF9B6BFF, "glut_verzauberer" to 0xFFFFB400, "kompositum_schmied" to 0xFFE0524C,
        "nebel_klingenmeister" to 0xFFA06BFF, "runen_golem" to 0xFFFFC857,
        "das_astral_monolith" to 0xFFFFC233, "der_wort_kaiser" to 0xFFFFB347, "die_schatten_matriarchin" to 0xFFE8365D,
        "der_imperativ_titan" to 0xFFFF4B3A, "die_satzbau_koenigin" to 0xFFE8365D, "das_neutral_orakel" to 0xFFFFB400,
    )
    /** Per-enemy sideways nudge (fraction of screen width, + = right). Raider's scythes were reaching into the card. */
    private val enemyShiftX = mapOf("praeposition_raider" to 0.08f)
    private val enemyCache = HashMap<String, EnemyAsset>()

    fun enemy(enemy: Enemy): EnemyAsset = enemyCache.getOrPut(enemy.id) {
        val prefix = (if (enemy.isBoss) "boss_" else "enemy_") + enemy.id
        EnemyAsset(enemy.id, enemy.name, resolver.set(prefix),
            Color(enemyAccent[enemy.id] ?: 0xFFFF6B63), enemy.isBoss,
            shiftXFrac = enemyShiftX[enemy.id] ?: 0f)
    }

    private fun hero(id: String, name: String, accent: Long) =
        CharacterAsset(id, name, resolver.set("player_$id"), Color(accent), price = CharacterRules.unlockCost(id))
}
