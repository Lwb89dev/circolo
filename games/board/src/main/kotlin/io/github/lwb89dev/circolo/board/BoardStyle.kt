package io.github.lwb89dev.circolo.board

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

/**
 * Seven realistic board styles spanning wood, marble, stone and Florentine leather.
 * Every texture and 3D piece is generated procedurally in JavaScript (`tools/board-generator`).
 */
@Serializable
enum class BoardStyle(
    @get:DrawableRes val squareDrawable: Int,
    @get:DrawableRes val backgammonDrawable: Int,
    @get:StringRes val titleRes: Int,
    @get:StringRes val subtitleRes: Int,
    val swatchLight: Color,
    val swatchDark: Color,
    val accent: Color,
    val coordinateColor: Color,
) {
    ENDGRAIN_WALNUT_MAPLE(
        squareDrawable = R.drawable.board_sq_endgrain_walnut_maple,
        backgammonDrawable = R.drawable.board_bg_endgrain_walnut_maple,
        titleRes = R.string.board_style_endgrain_title,
        subtitleRes = R.string.board_style_endgrain_sub,
        swatchLight = Color(0xFFE5CA9E),
        swatchDark = Color(0xFF42291C),
        accent = Color(0xFFD8B474),
        coordinateColor = Color(0xFFE7CFA4),
    ),
    CARRARA_NERO_MARBLE(
        squareDrawable = R.drawable.board_sq_carrara_nero_marble,
        backgammonDrawable = R.drawable.board_bg_carrara_nero_marble,
        titleRes = R.string.board_style_carrara_title,
        subtitleRes = R.string.board_style_carrara_sub,
        swatchLight = Color(0xFFEBE8E1),
        swatchDark = Color(0xFF1B1E22),
        accent = Color(0xFFC9A962),
        coordinateColor = Color(0xFFE6E2D8),
    ),
    VERDE_ALPI_TRAVERTINE(
        squareDrawable = R.drawable.board_sq_verde_alpi_travertine,
        backgammonDrawable = R.drawable.board_bg_verde_alpi_travertine,
        titleRes = R.string.board_style_verde_title,
        subtitleRes = R.string.board_style_verde_sub,
        swatchLight = Color(0xFFE6DBC5),
        swatchDark = Color(0xFF1A4230),
        accent = Color(0xFFC5A467),
        coordinateColor = Color(0xFFE4D8BC),
    ),
    MAHOGANY_BOXWOOD(
        squareDrawable = R.drawable.board_sq_mahogany_boxwood,
        backgammonDrawable = R.drawable.board_bg_mahogany_boxwood,
        titleRes = R.string.board_style_mahogany_title,
        subtitleRes = R.string.board_style_mahogany_sub,
        swatchLight = Color(0xFFE2C48C),
        swatchDark = Color(0xFF632419),
        accent = Color(0xFFDFBE84),
        coordinateColor = Color(0xFFEAD4A8),
    ),
    SLATE_ALABASTER(
        squareDrawable = R.drawable.board_sq_slate_alabaster,
        backgammonDrawable = R.drawable.board_bg_slate_alabaster,
        titleRes = R.string.board_style_slate_title,
        subtitleRes = R.string.board_style_slate_sub,
        swatchLight = Color(0xFFD6DFE6),
        swatchDark = Color(0xFF28333E),
        accent = Color(0xFF9EB0BE),
        coordinateColor = Color(0xFFD5E0E8),
    ),
    EBONY_OLIVEWOOD(
        squareDrawable = R.drawable.board_sq_ebony_olivewood,
        backgammonDrawable = R.drawable.board_bg_ebony_olivewood,
        titleRes = R.string.board_style_ebony_title,
        subtitleRes = R.string.board_style_ebony_sub,
        swatchLight = Color(0xFFD6A85E),
        swatchDark = Color(0xFF1D1714),
        accent = Color(0xFFCFA058),
        coordinateColor = Color(0xFFE5C484),
    ),
    LEATHER_BRASS(
        squareDrawable = R.drawable.board_sq_leather_brass,
        backgammonDrawable = R.drawable.board_bg_leather_brass,
        titleRes = R.string.board_style_leather_title,
        subtitleRes = R.string.board_style_leather_sub,
        swatchLight = Color(0xFFC47E44),
        swatchDark = Color(0xFF3E181B),
        accent = Color(0xFFD3AC5F),
        coordinateColor = Color(0xFFE8CA8A),
    ),
}

/** Exact normalized geometry matching `tools/board-generator/lib/boards.js`. */
object BoardGeometry {
    const val SQUARE_BORDER_FRAC = 64f / 1024f
    const val SQUARE_INNER_FRAC = 896f / 1024f

    const val BG_ASPECT = 1280f / 920f
    const val BG_FRAME_Y_FRAC = 44f / 920f
    const val BG_INNER_H_FRAC = 832f / 920f
    const val BG_LEFT_X0_FRAC = 44f / 1280f
    const val BG_LEFT_X1_FRAC = 560f / 1280f
    const val BG_BAR_X0_FRAC = 560f / 1280f
    const val BG_BAR_X1_FRAC = 644f / 1280f
    const val BG_RIGHT_X0_FRAC = 644f / 1280f
    const val BG_RIGHT_X1_FRAC = 1160f / 1280f
    const val BG_TRAY_X0_FRAC = 1176f / 1280f
    const val BG_TRAY_X1_FRAC = 1236f / 1280f
    const val BG_POINT_W_FRAC = 86f / 1280f
    const val BG_POINT_H_FRAC = 364f / 920f
}

/** Drawable resources for the JS-rendered 3D Staunton chess pieces, Dama pieces, Backgammon stones and 3D dice. */
object BoardPieceArt {
    @DrawableRes
    fun chess(kind: Char, white: Boolean): Int = when (kind.lowercaseChar()) {
        'k' -> if (white) R.drawable.board_chess_w_k else R.drawable.board_chess_b_k
        'q' -> if (white) R.drawable.board_chess_w_q else R.drawable.board_chess_b_q
        'r' -> if (white) R.drawable.board_chess_w_r else R.drawable.board_chess_b_r
        'b' -> if (white) R.drawable.board_chess_w_b else R.drawable.board_chess_b_b
        'n' -> if (white) R.drawable.board_chess_w_n else R.drawable.board_chess_b_n
        else -> if (white) R.drawable.board_chess_w_p else R.drawable.board_chess_b_p
    }

    @DrawableRes
    fun dama(king: Boolean, white: Boolean): Int = when {
        king && white -> R.drawable.board_dama_w_king
        king && !white -> R.drawable.board_dama_b_king
        white -> R.drawable.board_dama_w_man
        else -> R.drawable.board_dama_b_man
    }

    @DrawableRes
    fun backgammonChecker(white: Boolean): Int =
        if (white) R.drawable.board_bg_checker_w else R.drawable.board_bg_checker_b

    @DrawableRes
    fun die(value: Int): Int = when (value.coerceIn(1, 6)) {
        1 -> R.drawable.board_die_1
        2 -> R.drawable.board_die_2
        3 -> R.drawable.board_die_3
        4 -> R.drawable.board_die_4
        5 -> R.drawable.board_die_5
        else -> R.drawable.board_die_6
    }
}
