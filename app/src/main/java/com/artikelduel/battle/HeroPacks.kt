package com.artikelduel.battle

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloadable hero animations.
 *
 * The animated sheets of Astral Lexicon-Archon and Mythic Valkyrie-Vanguard are NOT in the APK (about 4-5 MB each).
 * The Heroes page offers a Download button on the hero; until it is downloaded the hero keeps its old static sprites
 * (res/drawable-nodpi/player_<id>_*.webp). Files live in filesDir/hero_packs/<id>/ and are read straight from disk.
 */
object HeroPackConfig {
    /** Where the packs are hosted: the `hero-packs/` folder of the repo (the repo must be public), see tools/bake_hero_packs.py. */
    const val BASE_URL = "https://raw.githubusercontent.com/artiklolabs-cyber/ArtikelDuel/main/hero-packs/"
}

data class PackFile(val name: String, val bytes: Long)
data class PackClip(val spec: SheetSpec, val bytes: Long) { val fileName: String get() = spec.resName + ".webp" }
data class PackDef(val bodyPx: Float, val portrait: PackFile, val clips: Map<HeroClip, PackClip>) {
    /** Every file of the pack, portrait first. */
    val files: List<PackFile> get() = listOf(portrait) + clips.values.map { PackFile(it.fileName, it.bytes) }
    val totalBytes: Long get() = files.sumOf { it.bytes }
}

class HeroPackStore(context: Context) {

    sealed interface State {
        data object NotInstalled : State
        data class Downloading(val fraction: Float) : State
        data object Installed : State
        data class Failed(val reason: String) : State
    }

    private val root = File(context.applicationContext.filesDir, "hero_packs")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow(HeroPackData.packs.keys.associateWith { if (installedOnDisk(it)) State.Installed else State.NotInstalled })
    val states: StateFlow<Map<String, State>> = _states.asStateFlow()

    fun hasPack(id: String) = HeroPackData.packs.containsKey(id)
    fun def(id: String): PackDef? = HeroPackData.packs[id]

    private fun dirOf(id: String) = File(root, id)

    private fun installedOnDisk(id: String): Boolean {
        val def = HeroPackData.packs[id] ?: return false
        val dir = dirOf(id)
        if (File(dir, MARKER).takeIf { it.exists() }?.readText()?.trim() != HeroPackData.VERSION.toString()) return false
        return def.files.all { f -> File(dir, f.name).let { it.exists() && it.length() == f.bytes } }
    }

    fun isInstalled(id: String) = _states.value[id] == State.Installed

    /** Sprite sheets from disk, or null when the pack is not downloaded (-> static sprites). */
    fun animFor(id: String): HeroAnimSet? {
        val def = HeroPackData.packs[id] ?: return null
        if (!isInstalled(id)) return null
        val dir = dirOf(id)
        return HeroAnimSet(def.bodyPx, def.clips.mapValues { (_, c) -> SheetRef(c.spec, file = File(dir, c.fileName)) })
    }

    /** Static idle portrait on the shared canvas (hero card), or null when not downloaded. */
    fun portraitFile(id: String): File? {
        val def = HeroPackData.packs[id] ?: return null
        return if (isInstalled(id)) File(dirOf(id), def.portrait.name) else null
    }

    /** Starts (or retries) the download in the background; it keeps going when the player leaves the page. */
    fun download(id: String) {
        val def = HeroPackData.packs[id] ?: return
        if (_states.value[id] is State.Downloading || isInstalled(id)) return
        set(id, State.Downloading(0f))
        scope.launch {
            try {
                val dir = dirOf(id)
                if (File(dir, MARKER).takeIf { it.exists() }?.readText()?.trim() != HeroPackData.VERSION.toString()) dir.deleteRecursively()   // art updated: start clean
                dir.mkdirs()
                val total = def.totalBytes.toFloat()
                var done = 0L
                for (f in def.files) {
                    val dest = File(dir, f.name)
                    if (dest.exists() && dest.length() == f.bytes) { done += f.bytes; continue }
                    val tmp = File(dir, f.name + ".part")
                    val conn = (URL(HeroPackConfig.BASE_URL + id + "/" + f.name).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000; readTimeout = 20_000
                    }
                    try {
                        if (conn.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conn.responseCode}")
                        conn.inputStream.use { input ->
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    done += n
                                    set(id, State.Downloading((done / total).coerceAtMost(0.99f)))
                                }
                            }
                        }
                    } finally { conn.disconnect() }
                    if (tmp.length() != f.bytes) { tmp.delete(); error("incomplete file ${f.name}") }
                    dest.delete(); tmp.renameTo(dest)
                }
                File(dir, MARKER).writeText(HeroPackData.VERSION.toString())
                set(id, State.Installed)
            } catch (e: Throwable) {
                set(id, State.Failed(e.message ?: "download failed"))
            }
        }
    }

    private fun set(id: String, s: State) = _states.update { it + (id to s) }

    private companion object { const val MARKER = "complete.txt" }
}
