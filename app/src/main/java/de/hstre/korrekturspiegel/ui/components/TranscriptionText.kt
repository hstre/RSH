package de.hstre.korrekturspiegel.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import de.hstre.korrekturspiegel.ui.theme.KorrekturFarben
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben

/**
 * Stellt eine Transkriptionszeile dar: normaler Text in Textfarbe, unsichere
 * Spannen blau hervorgehoben.
 *
 * Die Darstellung erzeugt keine neuen Zeilenumbrueche im Text und veraendert
 * den Text nicht — sie faerbt ihn nur ein.
 */
@Composable
fun TranscriptionText(
    text: String,
    uncertainties: List<OcrUncertainty>,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    val farben = korrekturFarben
    Text(
        text = annotateUncertainties(text, uncertainties, farben),
        modifier = modifier,
        style = style,
        color = farben.text,
    )
}

/**
 * Baut den [AnnotatedString] mit blauen Unsicherheitsspannen.
 *
 * Robust gegen Indizes ausserhalb des Textes: Spannen werden auf die
 * Textlaenge begrenzt und ueberlappende Spannen zusammengefasst, damit
 * `addStyle` nie mit ungueltigen Bereichen aufgerufen wird.
 */
fun annotateUncertainties(
    text: String,
    uncertainties: List<OcrUncertainty>,
    farben: KorrekturFarben,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = SpanStyle(
        color = farben.unsicher,
        background = farben.unsicherHintergrund,
        fontWeight = FontWeight.Medium,
    )
    uncertainties
        .mapNotNull { uncertainty ->
            val start = uncertainty.start.coerceIn(0, text.length)
            val end = uncertainty.end.coerceIn(start, text.length)
            if (end > start) start to end else null
        }
        .sortedBy { it.first }
        .forEach { (start, end) -> addStyle(style, start, end) }
}
