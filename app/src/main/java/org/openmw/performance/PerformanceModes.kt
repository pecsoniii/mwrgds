package org.openmw.performance

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.openmw.Constants
import org.openmw.utils.GameFilesPreferences
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * RG DS: one choice that sets textures, view distance and frame cap together.
 *
 * Every mode writes the same keys ([modeSettings] fills them all in), so going from one mode to
 * another never leaves a value of the old one behind. Anything not listed there belongs to the
 * player and is never touched.
 *
 * The engine reads its settings only when it starts and writes them back when it closes, so a mode
 * chosen during play is stored and written to the files at the next start.
 */
enum class PerformanceMode(
    val id: String,
    val label: String,
    val summary: String,
    val demake: Boolean,
    val frameCap: Int,
    private val viewDistance: Int,
    private val culling: Int,
    /** Gives up screen effects, distant actors' activity and small far objects for speed. */
    private val lean: Boolean,
) {
    MAX(
        "max", "Max performance",
        "Highest frame rate. Demake textures, shorter view, up to 60 fps.",
        demake = true, frameCap = 60, viewDistance = 3000, culling = 12, lean = true,
    ),
    BALANCED(
        "balanced", "Balanced",
        "Demake textures and a normal view, held at a steady 30 fps.",
        demake = true, frameCap = 30, viewDistance = 4000, culling = 8, lean = false,
    ),
    LOOKS(
        "looks", "Best looks",
        "Original textures and a longer view. The slowest mode.",
        demake = false, frameCap = 30, viewDistance = 5000, culling = 6, lean = false,
    ),
    BATTERY(
        "battery", "Battery saver",
        "Demake textures, short view and 20 fps, for longer play.",
        demake = true, frameCap = 20, viewDistance = 2500, culling = 12, lean = true,
    );

    val modeSettings: List<ModeSetting>
        get() = listOf(
            ModeSetting("Video", "framerate limit", "$frameCap"),
            // Time the engine may spend per frame on preparing new areas; follows the frame cap.
            ModeSetting("Cells", "target framerate", "$frameCap"),
            ModeSetting("Camera", "viewing distance", "$viewDistance"),
            ModeSetting("Camera", "small feature culling pixel size", "$culling"),
            ModeSetting("Terrain", "object paging min size", if (lean) "0.04" else "0.03"),
            ModeSetting("Post Processing", "enabled", "${!lean}"),
            ModeSetting("Game", "actors processing range", if (lean) "3584" else "7168"),
            // Demake art is drawn unfiltered on purpose; the original textures need filtering.
            ModeSetting("General", "texture mag filter", if (demake) "nearest" else "linear"),
            ModeSetting("General", "texture min filter", if (demake) "nearest" else "linear"),
            ModeSetting("General", "texture mipmap", if (demake) "nearest" else "linear"),
        )

    companion object {
        val DEFAULT = BALANCED
        fun of(id: String?): PerformanceMode = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

object PerformanceModes {
    private const val TAG = "PerformanceModes"

    /** Bump when any mode's values change, so an updated app writes the chosen mode again once. */
    private const val TABLE_VERSION = 1
    private const val BACKUP_SUFFIX = ".before-performance-modes"
    private val lock = Mutex()

    fun stamp(mode: PerformanceMode) = "${mode.id}@$TABLE_VERSION"

    /** Stores the choice. With [now] it is also written to the files, for use while no game runs. */
    suspend fun choose(context: Context, mode: PerformanceMode, now: Boolean): Boolean {
        GameFilesPreferences.savePerformanceMode(context, mode.id)
        return if (now) applyIfNeeded(context) else true
    }

    /**
     * Writes the chosen mode into settings.cfg and openmw.cfg if it is not there yet. Called right
     * before the engine starts. Never throws: a mode that cannot be written must not stop the game.
     */
    suspend fun applyIfNeeded(context: Context): Boolean = lock.withLock {
        try {
            val mode = PerformanceMode.of(GameFilesPreferences.loadPerformanceMode(context).first())
            val stamp = stamp(mode)
            if (GameFilesPreferences.loadAppliedPerformanceMode(context).first() == stamp) return true
            val written = withContext(Dispatchers.IO) { write(mode) }
            if (written) GameFilesPreferences.saveAppliedPerformanceMode(context, stamp)
            written
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "performance mode not applied", e)
            false
        }
    }

    /** After settings.cfg was reset to the shipped defaults, the mode has to be written again. */
    suspend fun forgetApplied(context: Context) = GameFilesPreferences.saveAppliedPerformanceMode(context, "")

    private fun write(mode: PerformanceMode): Boolean {
        val settings = File(Constants.SETTINGS_FILE)
        val cfg = File(Constants.USER_OPENMW_CFG)
        if (!settings.isFile || !cfg.isFile) return false
        // Both new texts are built before the first write, so a bad read changes neither file.
        val oldSettings = settings.readText()
        val oldCfg = cfg.readText()
        val newSettings = ConfigText.applySettings(oldSettings, mode.modeSettings)
        val newCfg = ConfigText.setDemake(oldCfg, mode.demake) { File(it).isDirectory }
        replace(cfg, oldCfg, newCfg)
        replace(settings, oldSettings, newSettings)
        Log.i(TAG, "wrote ${stamp(mode)}")
        return true
    }

    /** Swaps the whole file in one step, so a crash or a full card cannot leave half a config. */
    private fun replace(file: File, old: String, new: String) {
        if (old == new) return
        val backup = File(file.path + BACKUP_SUFFIX)
        if (!backup.exists()) file.copyTo(backup)
        val temp = File(file.path + ".new")
        try {
            temp.writeText(new)
            check(temp.readText() == new) { "could not write ${temp.name}" }
            try {
                Files.move(
                    temp.toPath(), file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temp.delete()
        }
    }
}
