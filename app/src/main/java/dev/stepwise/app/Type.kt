package dev.stepwise.app

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*

@OptIn(ExperimentalTextApi::class)
private fun sans(heading: Boolean) = FontFamily(
    (if (heading) listOf(400, 500, 600, 700, 800) else listOf(400, 500, 600, 700)).map { weight ->
        Font(
            resId = if (heading) R.font.google_sans_flex else R.font.google_sans,
            weight = FontWeight(weight),
            variationSettings = if (heading) FontVariation.Settings(
                FontVariation.weight(weight), FontVariation.width(108f)
            ) else FontVariation.Settings(FontVariation.weight(weight))
        )
    }
)

private val body = sans(false)
private val heading = sans(true)
val StepwiseType = with(Typography()) {
    Typography(
        displayLarge = displayLarge.copy(fontFamily = heading),
        displayMedium = displayMedium.copy(fontFamily = heading),
        displaySmall = displaySmall.copy(fontFamily = heading),
        headlineLarge = headlineLarge.copy(fontFamily = heading),
        headlineMedium = headlineMedium.copy(fontFamily = heading),
        headlineSmall = headlineSmall.copy(fontFamily = heading),
        titleLarge = titleLarge.copy(fontFamily = heading),
        titleMedium = titleMedium.copy(fontFamily = heading),
        titleSmall = titleSmall.copy(fontFamily = heading),
        bodyLarge = bodyLarge.copy(fontFamily = body),
        bodyMedium = bodyMedium.copy(fontFamily = body),
        bodySmall = bodySmall.copy(fontFamily = body),
        labelLarge = labelLarge.copy(fontFamily = body),
        labelMedium = labelMedium.copy(fontFamily = body),
        labelSmall = labelSmall.copy(fontFamily = body)
    )
}
