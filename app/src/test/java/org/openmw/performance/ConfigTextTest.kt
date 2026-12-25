package org.openmw.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTextTest {
    private val settings = """
        [Video]
        framerate limit = 30
        # framerate limit = 99 in a comment stays
        [Camera]
        viewing distance = 4000
        [Terrain]
        distant terrain = false
        [Cells]
        target framerate = 30
    """.trimIndent()

    private val cfg = """
        # my list
        data="/sdcard/Games/Base"
        data="/data/user/0/app/files/Demake-1.9.1/00 Vanilla"
        ;data="/data/user/0/app/files/Demake-1.9.1/04 Tamriel Data"
        data="/sdcard/Games/NotDemakeAtAll"
        content=Morrowind.esm
        ;content=Demake.esp
    """.trimIndent()

    @Test
    fun replacesOnlyInsideTheNamedSection() {
        val out = ConfigText.applySettings(settings, listOf(ModeSetting("Video", "framerate limit", "60")))
        assertTrue(out.contains("[Video]\nframerate limit = 60\n# framerate limit = 99"))
        assertTrue(out.contains("target framerate = 30"))
        assertEquals(settings.lines().size, out.lines().size)
    }

    @Test
    fun addsMissingKeysAndSections() {
        val out = ConfigText.applySettings(
            settings,
            listOf(ModeSetting("Terrain", "object paging", "true"), ModeSetting("Water", "shader", "false")),
        )
        assertTrue(out.contains("[Terrain]\nobject paging = true\ndistant terrain = false"))
        assertTrue(out.trimEnd().endsWith("[Water]\nshader = false"))
    }

    @Test
    fun equalNumbersAndUnchangedFilesAreLeftAlone() {
        val same = ConfigText.applySettings(settings, listOf(ModeSetting("Camera", "viewing distance", "4000.0")))
        assertSame(settings, same)
    }

    @Test
    fun keepsWindowsLineEndings() {
        val dos = settings.replace("\n", "\r\n")
        val out = ConfigText.applySettings(dos, listOf(ModeSetting("Camera", "viewing distance", "3000")))
        assertTrue(out.contains("viewing distance = 3000\r\n"))
        assertFalse(out.replace("\r\n", "").contains("\n"))
        assertSame(dos, ConfigText.applySettings(dos, listOf(ModeSetting("Camera", "viewing distance", "4000"))))
    }

    @Test
    fun applyingTwiceChangesNothingMore() {
        val values = listOf(ModeSetting("Water", "shader", "false"), ModeSetting("Terrain", "lod factor", "1.0"))
        val once = ConfigText.applySettings(settings, values)
        assertEquals(once, ConfigText.applySettings(once, values))
    }

    @Test
    fun demakeOffDisablesOnlyDemakeFolders() {
        val out = ConfigText.setDemake(cfg, on = false) { true }
        assertTrue(out.contains("\n;data=\"/data/user/0/app/files/Demake-1.9.1/00 Vanilla\""))
        assertTrue(out.contains("\ndata=\"/sdcard/Games/NotDemakeAtAll\""))
        assertTrue(out.contains("\n;content=Demake.esp"))
        assertEquals(out, ConfigText.setDemake(out, on = false) { true })
    }

    @Test
    fun demakeOnEnablesFoldersThatExist() {
        val on = ConfigText.setDemake(cfg, on = true) { true }
        assertFalse(on.contains(";data="))
        val missing = ConfigText.setDemake(cfg, on = true) { false }
        assertEquals(cfg, missing)
    }

    @Test
    fun demakeRoundTripRestoresTheFile() {
        val allOn = ConfigText.setDemake(cfg, on = true) { true }
        assertEquals(allOn, ConfigText.setDemake(ConfigText.setDemake(allOn, false) { true }, true) { true })
    }

    @Test
    fun findsDemakeWhetherOnOrOff() {
        assertTrue(ConfigText.hasDemake(cfg))
        assertTrue(ConfigText.hasDemake(ConfigText.setDemake(cfg, false) { true }))
        assertFalse(ConfigText.hasDemake("data=\"/sdcard/Games/Base\"\ncontent=Demake.esp"))
    }
}
