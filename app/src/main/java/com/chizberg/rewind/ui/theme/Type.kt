package com.chizberg.rewind.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.chizberg.rewind.R

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(
    @FontRes res: Int,
    weights: IntRange,
) = FontFamily(
    (weights step 100).map { weight ->
        Font(
            res,
            FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

@FontRes
val SansFont = R.font.inter
private val RewindSans = variableFamily(SansFont, 400..700)
val RewindSerif =
    FontFamily(
        Font(R.font.pt_serif_regular, FontWeight.Normal),
        Font(R.font.pt_serif_bold, FontWeight.Bold),
    )

private fun TextStyle.sans() = copy(fontFamily = RewindSans, letterSpacing = 0.sp)

val Typography =
    Typography().run {
        copy(
            displayLarge = displayLarge.sans(),
            displayMedium = displayMedium.sans(),
            displaySmall = displaySmall.sans(),
            headlineLarge = headlineLarge.sans(),
            headlineMedium = headlineMedium.sans(),
            headlineSmall = headlineSmall.sans(),
            titleLarge = titleLarge.sans().copy(fontWeight = FontWeight.SemiBold),
            titleMedium = titleMedium.sans(),
            titleSmall = titleSmall.sans(),
            bodyLarge = bodyLarge.sans(),
            bodyMedium = bodyMedium.sans(),
            bodySmall = bodySmall.sans(),
            labelLarge = labelLarge.sans(),
            labelMedium = labelMedium.sans(),
            labelSmall = labelSmall.sans(),
        )
    }
