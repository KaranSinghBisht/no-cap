package com.no_cap.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.no_cap.R

private fun variable(resId: Int, weight: FontWeight, style: FontStyle = FontStyle.Normal) = Font(
    resId = resId,
    weight = weight,
    style = style,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Baskerville = FontFamily(
    variable(R.font.libre_baskerville, FontWeight.Normal),
    variable(R.font.libre_baskerville, FontWeight.Bold),
    variable(R.font.libre_baskerville_italic, FontWeight.Normal, FontStyle.Italic),
    variable(R.font.libre_baskerville_italic, FontWeight.Bold, FontStyle.Italic),
)

val Marker = FontFamily(Font(R.font.permanent_marker, FontWeight.Normal))

val Handwriting = FontFamily(
    variable(R.font.caveat, FontWeight.Normal),
    variable(R.font.caveat, FontWeight.Bold),
)

/** Sizes from the report-card sheet. Handwriting stays at 16sp or larger. */
object NoCapType {
    val masthead = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = 4.6.sp,
        color = NoCapColors.ink,
    )
    val subtitle = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Italic,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NoCapColors.inkSoft,
    )
    val callTitle = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 30.sp,
        color = NoCapColors.ink,
    )
    val heading = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = NoCapColors.ink,
    )
    val name = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = NoCapColors.ink,
    )
    val body = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = NoCapColors.ink,
    )
    val bodyLarge = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = NoCapColors.ink,
    )
    val small = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NoCapColors.inkSoft,
    )
    val credit = small.copy(fontStyle = FontStyle.Italic)
    val label = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.3.sp,
        color = NoCapColors.inkSoft,
    )
    val button = TextStyle(
        fontFamily = Baskerville,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
    )
    val italic = body.copy(fontStyle = FontStyle.Italic)
    val hand = TextStyle(
        fontFamily = Handwriting,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = NoCapColors.redInk,
    )
    val handLarge = hand.copy(fontSize = 18.sp, lineHeight = 22.sp)
    val note = hand.copy(fontSize = 16.sp, lineHeight = 20.sp)
    val grade = TextStyle(
        fontFamily = Marker,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 34.sp,
    )
    val gradeSmall = grade.copy(fontSize = 22.sp, lineHeight = 24.sp)
    val gradeWord = TextStyle(
        fontFamily = Marker,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 15.sp,
    )
}

val Typography = Typography(
    displaySmall = NoCapType.masthead,
    headlineSmall = NoCapType.callTitle,
    titleLarge = NoCapType.heading,
    titleMedium = NoCapType.name,
    bodyLarge = NoCapType.bodyLarge,
    bodyMedium = NoCapType.body,
    bodySmall = NoCapType.small,
    labelLarge = NoCapType.button,
    labelMedium = NoCapType.label,
    labelSmall = NoCapType.label,
)
