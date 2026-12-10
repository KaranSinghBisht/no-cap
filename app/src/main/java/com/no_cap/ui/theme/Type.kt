package com.no_cap.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.no_cap.R

private fun archivo(weight: Int, width: Float) = Font(
    resId = R.font.archivo,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.width(width),
    ),
)

private fun chivo(weight: Int) = Font(
    resId = R.font.chivo_mono,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Body width. Headings use [ArchivoCondensed] (wdth 62). */
val Archivo = FontFamily((500..900 step 100).map { archivo(it, 100f) })

val ArchivoCondensed = FontFamily(listOf(700, 800, 900).map { archivo(it, 62f) })

val ArchivoNav = FontFamily(archivo(800, 75f))

val ChivoMono = FontFamily(listOf(500, 600, 700, 800).map { chivo(it) })

/** Sizes from the E2 sheet. Headings are extra-condensed caps. Numbers are mono. */
object NoCapType {
    val masthead = TextStyle(
        fontFamily = ArchivoCondensed,
        fontWeight = FontWeight.Black,
        fontSize = 38.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.005.em,
        color = NoCapColors.onGround,
    )
    val screenTitle = masthead.copy(fontSize = 28.sp, lineHeight = 28.sp)
    val heading = TextStyle(
        fontFamily = ArchivoCondensed,
        fontWeight = FontWeight.Black,
        fontSize = 27.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.005.em,
        color = NoCapColors.ink,
    )
    val symbol = heading.copy(fontSize = 44.sp, lineHeight = 44.sp, color = NoCapColors.onGround)
    val nav = TextStyle(
        fontFamily = ArchivoNav,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.05.em,
        color = NoCapColors.text3,
    )
    val stamp = TextStyle(
        fontFamily = ArchivoCondensed,
        fontWeight = FontWeight.Black,
        fontSize = 21.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.04.em,
        color = NoCapColors.ink,
    )
    val stampLarge = stamp.copy(fontSize = 27.sp, lineHeight = 27.sp)
    val name = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        color = NoCapColors.ink,
    )
    val body = TextStyle(
        fontFamily = Archivo,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = NoCapColors.ink,
    )
    val bodyLarge = body.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val small = body.copy(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, color = NoCapColors.text2)
    val credit = small.copy(fontSize = 11.5.sp, lineHeight = 16.sp, color = NoCapColors.onGround)
    val eyebrow = TextStyle(
        fontFamily = ChivoMono,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.07.em,
        color = NoCapColors.text3,
    )
    val hero = TextStyle(
        fontFamily = ChivoMono,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.05).em,
        color = NoCapColors.ink,
    )
    val heroFrom = hero.copy(fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = NoCapColors.text3)
    val chip = TextStyle(
        fontFamily = ChivoMono,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.02).em,
    )
    val button = TextStyle(
        fontFamily = ArchivoCondensed,
        fontWeight = FontWeight.Black,
        fontSize = 16.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.04.em,
        color = NoCapColors.ink,
    )
    val label = eyebrow
    val subtitle = small
    val callTitle = symbol
    val italic = body
}

val Typography = Typography(
    displaySmall = NoCapType.masthead,
    headlineSmall = NoCapType.symbol,
    titleLarge = NoCapType.heading,
    titleMedium = NoCapType.name,
    bodyLarge = NoCapType.bodyLarge,
    bodyMedium = NoCapType.body,
    bodySmall = NoCapType.small,
    labelLarge = NoCapType.button,
    labelMedium = NoCapType.eyebrow,
    labelSmall = NoCapType.eyebrow,
)
