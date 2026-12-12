package com.alariamichael.friday

import android.content.Context
import android.graphics.Color

internal data class HudPalette(
    val name: String,
    val primary: Int,
    val highlight: Int,
    val deep: Int,
    val aliases: List<String>,
)

internal object HudPalettes {
    private const val PREFS = "friday_hud"
    private const val KEY_PALETTE = "palette"

    val all = listOf(
        HudPalette("orange", Color.parseColor("#FF6A00"), Color.parseColor("#FFC06A"), Color.parseColor("#642507"), listOf("orange", "amber", "gold")),
        HudPalette("blue", Color.parseColor("#168CFF"), Color.parseColor("#8DD8FF"), Color.parseColor("#082D68"), listOf("blue", "ice blue")),
        HudPalette("cyan", Color.parseColor("#00D9D0"), Color.parseColor("#9FFFF5"), Color.parseColor("#064A54"), listOf("cyan", "teal", "turquoise")),
        HudPalette("purple", Color.parseColor("#9A5CFF"), Color.parseColor("#D8B3FF"), Color.parseColor("#35105F"), listOf("purple", "violet")),
        HudPalette("pink", Color.parseColor("#FF4FA3"), Color.parseColor("#FFC0E0"), Color.parseColor("#67133D"), listOf("pink", "magenta")),
        HudPalette("green", Color.parseColor("#32D583"), Color.parseColor("#B3FFD3"), Color.parseColor("#075333"), listOf("green", "lime")),
        HudPalette("red", Color.parseColor("#FF4B55"), Color.parseColor("#FFB0A8"), Color.parseColor("#64161D"), listOf("red", "crimson")),
        HudPalette("white", Color.parseColor("#C8D6E8"), Color.parseColor("#FFFFFF"), Color.parseColor("#34445A"), listOf("white", "silver")),
    )

    fun load(context: Context): HudPalette {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PALETTE, null)
        return all.firstOrNull { it.name == name } ?: all.first()
    }

    fun save(context: Context, palette: HudPalette) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PALETTE, palette.name)
            .apply()
    }

    fun fromName(name: String): HudPalette? = all.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun fromVoiceCommand(command: String): HudPalette? {
        val normalized = command.lowercase()
        val asksToChange = Regex("\\b(change|switch|set|make|turn)\\b").containsMatchIn(normalized)
        val targetsHud = Regex("\\b(hud|holographic|interface|display|theme|color|colour|screen)\\b")
            .containsMatchIn(normalized)
        if (!asksToChange || !targetsHud) return null

        return all.flatMap { palette ->
            palette.aliases.mapNotNull { alias ->
                Regex("\\b${Regex.escape(alias)}\\b").find(normalized)?.let { it.range.last to palette }
            }
        }.maxByOrNull { it.first }?.second
    }
}
