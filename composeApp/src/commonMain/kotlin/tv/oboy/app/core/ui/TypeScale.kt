package tv.oboy.app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight

data class OboyTypeScale(
    val labelXs: TextStyle,
    val labelSm: TextStyle,
    val bodySm: TextStyle,
    val bodyMd: TextStyle,
    val bodyLg: TextStyle,
    val titleSm: TextStyle,
    val titleMd: TextStyle,
    val titleLg: TextStyle,
    val displaySm: TextStyle,
    val displayMd: TextStyle,
)

internal val LocalOboyTypeScale = staticCompositionLocalOf {
    OboyTypeScale(
        labelXs = TextStyle(fontSize = OboyTokens.Type.labelXs, lineHeight = OboyTokens.LineHeight.labelXs, fontWeight = FontWeight.Medium),
        labelSm = TextStyle(fontSize = OboyTokens.Type.labelSm, lineHeight = OboyTokens.LineHeight.labelSm, fontWeight = FontWeight.Medium),
        bodySm = TextStyle(fontSize = OboyTokens.Type.bodySm, lineHeight = OboyTokens.LineHeight.bodySm, fontWeight = FontWeight.Normal),
        bodyMd = TextStyle(fontSize = OboyTokens.Type.bodyMd, lineHeight = OboyTokens.LineHeight.bodyMd, fontWeight = FontWeight.Normal),
        bodyLg = TextStyle(fontSize = OboyTokens.Type.bodyLg, lineHeight = OboyTokens.LineHeight.bodyLg, fontWeight = FontWeight.Medium),
        titleSm = TextStyle(fontSize = OboyTokens.Type.titleSm, lineHeight = OboyTokens.LineHeight.titleSm, fontWeight = FontWeight.Bold),
        titleMd = TextStyle(fontSize = OboyTokens.Type.titleMd, lineHeight = OboyTokens.LineHeight.titleMd, fontWeight = FontWeight.Bold),
        titleLg = TextStyle(fontSize = OboyTokens.Type.titleLg, lineHeight = OboyTokens.LineHeight.titleLg, fontWeight = FontWeight.Bold),
        displaySm = TextStyle(fontSize = OboyTokens.Type.displaySm, lineHeight = OboyTokens.LineHeight.displaySm, fontWeight = FontWeight.ExtraBold),
        displayMd = TextStyle(fontSize = OboyTokens.Type.displayMd, lineHeight = OboyTokens.LineHeight.displayMd, fontWeight = FontWeight.ExtraBold),
    )
}

val MaterialTheme.oboyTypeScale: OboyTypeScale
    @Composable
    get() = LocalOboyTypeScale.current
