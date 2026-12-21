package uk.org.rundell.glucorelaywearos.ui.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

private val GlucoRelayColors = Colors(
    primary = GlucoGreen,
    primaryVariant = GlucoGreenDark,
    secondary = GlucoGreen,
    error = GlucoDanger,
)

@Composable
fun GlucoRelayWearOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = GlucoRelayColors,
        content = content,
    )
}
