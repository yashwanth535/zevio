package com.example.castplayer.player

import android.content.Context
import kotlin.math.roundToInt

data class SubtitleAppearance(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val size: Int = 5,
    val color: Int = 0xFFFFFF,
    val outline: Int = 1,
    val outlineColor: Int = 0x000000,
    val bottomMargin: Int = 250,
    val brightness: Int = 100,
    val contrast: Int = 100
) {
    /**
     * The freetype relative size below is ignored by some styled subtitle renderers
     * (notably ASS/SSA). VLC's SPU text scale is applied across renderers where
     * possible, so derive a percentage from the size control as well. The
     * slider maps linearly around size 5 as the neutral 100% setting.
     */
    private val crossRendererScale: Int
        get() = ((size.coerceIn(1, 10) / 5f) * 100f).roundToInt().coerceIn(10, 500)

    fun vlcOptions(): List<String> = buildList {
        add("--sub-text-scale=$crossRendererScale")
        add("--freetype-color=${color and 0xFFFFFF}")
        add("--freetype-outline-color=${outlineColor and 0xFFFFFF}")
        add("--freetype-outline-thickness=${outline.coerceIn(0, 8)}")
        add(if (outline > 0) "--freetype-outline-opacity=255" else "--freetype-outline-opacity=0")
        add("--sub-margin=${bottomMargin.coerceIn(0, 500)}")
        add("--video-filter=adjust")
        add("--brightness=${brightness.coerceIn(0, 200) / 100f}")
        add("--contrast=${contrast.coerceIn(0, 200) / 100f}")
        add(if (bold) "--freetype-bold" else "--no-freetype-bold")
        if (italic) add("--freetype-font=/system/fonts/Roboto-Italic.ttf")
    }

    fun save(context: Context) {
        context.getSharedPreferences("player_subtitle_appearance", Context.MODE_PRIVATE).edit()
            .putBoolean("bold", bold)
            .putBoolean("italic", italic)
            .putInt("size_v7", size)
            .putInt("color", color)
            .putInt("outline_v2", outline)
            .putInt("outline_color", outlineColor)
            .putInt("bottom_margin_v2", bottomMargin)
            .putInt("brightness", brightness)
            .putInt("contrast", contrast)
            .apply()
    }

    companion object {
        fun load(context: Context): SubtitleAppearance {
            val prefs = context.getSharedPreferences("player_subtitle_appearance", Context.MODE_PRIVATE)
            val previousBottomMargin = prefs.getInt("bottom_margin", 250)
            val previousOutline = prefs.getInt("outline", 1)
            return SubtitleAppearance(
                bold = prefs.getBoolean("bold", false),
                italic = prefs.getBoolean("italic", false),
                size = prefs.getInt("size_v7", 5).coerceIn(1, 10),
                color = prefs.getInt("color", 0xFFFFFF),
                outline = prefs.getInt("outline_v2", if (previousOutline == 4) 1 else previousOutline).coerceIn(0, 8),
                outlineColor = prefs.getInt("outline_color", 0x000000) and 0xFFFFFF,
                bottomMargin = prefs.getInt(
                    "bottom_margin_v2",
                    if (previousBottomMargin == 24) 250 else previousBottomMargin
                ).coerceIn(0, 500),
                brightness = prefs.getInt("brightness", 100).coerceIn(0, 200),
                contrast = prefs.getInt("contrast", 100).coerceIn(0, 200)
            )
        }
    }
}
