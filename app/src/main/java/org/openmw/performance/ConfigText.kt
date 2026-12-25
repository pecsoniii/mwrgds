package org.openmw.performance

/** One `settings.cfg` value a performance mode owns while it is selected. */
data class ModeSetting(val section: String, val key: String, val value: String)

/**
 * Text edits behind the performance modes. Plain strings in and out, no Android types and no files,
 * so every rule here is covered by a JVM unit test.
 *
 * Both functions leave every line they do not own exactly as it was, including its line ending, and
 * return an equal string when nothing needs to change.
 */
object ConfigText {
    private val dataLine = Regex("""^\s*;?\s*data\s*=(.*)$""")

    /** Sets each value inside its own section, adding the key or the section when it is missing. */
    fun applySettings(text: String, settings: List<ModeSetting>): String {
        val newline = if (text.contains("\r\n")) "\r\n" else "\n"
        val lines = text.split('\n').map { it.removeSuffix("\r") }.toMutableList()
        settings.forEach { put(lines, it) }
        return lines.joinToString(newline).let { if (it == text.replace("\r\n", "\n").replace("\n", newline)) text else it }
    }

    private fun put(lines: MutableList<String>, setting: ModeSetting) {
        val header = "[${setting.section}]"
        val entry = "${setting.key} = ${setting.value}"
        val start = lines.indexOfFirst { it.trim().equals(header, ignoreCase = true) }
        if (start < 0) {
            while (lines.isNotEmpty() && lines.last().isBlank()) lines.removeAt(lines.lastIndex)
            if (lines.isNotEmpty()) lines.add("")
            lines.add(header)
            lines.add(entry)
            lines.add("")
            return
        }
        for (i in start + 1 until lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("[") && line.endsWith("]")) break
            // Comments are whole lines in this format, and '=' appears in some of them.
            if (line.startsWith("#") || '=' !in line) continue
            if (line.substringBefore('=').trim().equals(setting.key, ignoreCase = true)) {
                // The engine writes floats its own way ("4000" or "4000.0"); equal numbers are equal.
                if (!sameValue(line.substringAfter('=').trim(), setting.value)) lines[i] = entry
                return
            }
        }
        lines.add(start + 1, entry)
    }

    private fun sameValue(a: String, b: String): Boolean {
        if (a == b) return true
        val x = a.toDoubleOrNull() ?: return false
        val y = b.toDoubleOrNull() ?: return false
        return x == y
    }

    /** True when `openmw.cfg` lists at least one Demake texture folder, enabled or not. */
    fun hasDemake(text: String): Boolean = text.split('\n').any { demakePath(it) != null }

    /**
     * Turns every Demake texture folder on or off by adding or removing the `;` this launcher uses
     * for a disabled entry. A folder is only turned on when [exists] says it is really there, because
     * the later folders win and a missing one would silently change nothing.
     */
    fun setDemake(text: String, on: Boolean, exists: (String) -> Boolean): String =
        text.split('\n').joinToString("\n") { line ->
            val path = demakePath(line) ?: return@joinToString line
            val disabled = line.trimStart().startsWith(";")
            when {
                on && disabled && exists(path) -> line.trimStart().removePrefix(";").trimStart()
                !on && !disabled -> ";" + line.trimStart()
                else -> line
            }
        }

    private fun demakePath(line: String): String? {
        val value = dataLine.find(line.removeSuffix("\r"))?.groupValues?.get(1) ?: return null
        val path = value.trim().removeSurrounding("\"")
        return path.takeIf { p -> p.split('/', '\\').any { it.startsWith("Demake", ignoreCase = true) } }
    }
}
