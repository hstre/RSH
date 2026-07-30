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
import androidx.compose.ui.text.style.TextDecoration
import de.hstre.korrekturspiegel.ui.theme.KorrekturFarben
import de.hstre.korrekturspiegel.ui.theme.korrekturFarben
import de.hstre.korrekturspiegel.util.DiffSpan

/**
 * Stellt die korrigierte Zeile dar: unveraenderter Text normal, eingefuegte
 * und ersetzte Zeichen **rot**.
 *
 * Ausgabe ueber `AnnotatedString`, kein HTML. Der Text wird nicht neu
 * umbrochen und nicht veraendert — nur eingefaerbt.
 */
@Composable
fun CorrectionText(
    text: String,
    insertedSpans: List<DiffSpan>,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
) {
    val farben = korrekturFarben
    Text(
        text = annotateCorrections(text, insertedSpans, farben),
        modifier = modifier,
        style = style,
        color = farben.text,
    )
}

/** Baut den [AnnotatedString] mit roten Einfuegungen. */
fun annotateCorrections(
    text: String,
    insertedSpans: List<DiffSpan>,
    farben: KorrekturFarben,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = SpanStyle(color = farben.korrektur, fontWeight = FontWeight.SemiBold)
    insertedSpans
        .mapNotNull { span -> span.clampTo(text.length) }
        .forEach { (start, end) -> addStyle(style, start, end) }
}

/**
 * Baut den [AnnotatedString] der Originalzeile: unsichere Stellen blau,
 * weggefallene Zeichen rot durchgestrichen.
 *
 * Beide Markierungen koennen zusammentreffen; die Durchstreichung wird zuletzt
 * gesetzt, damit sie sichtbar bleibt.
 */
fun annotateOriginalWithDeletions(
    text: String,
    uncertainSpans: List<IntRange>,
    deletedSpans: List<DiffSpan>,
    farben: KorrekturFarben,
): AnnotatedString = buildAnnotatedString {
    append(text)
    val uncertainStyle = SpanStyle(
        color = farben.unsicher,
        background = farben.unsicherHintergrund,
    )
    uncertainSpans
        .mapNotNull { DiffSpan(it.first, it.last + 1).clampTo(text.length) }
        .forEach { (start, end) -> addStyle(uncertainStyle, start, end) }

    val deletedStyle = SpanStyle(
        color = farben.korrektur,
        textDecoration = TextDecoration.LineThrough,
    )
    deletedSpans
        .mapNotNull { it.clampTo(text.length) }
        .forEach { (start, end) -> addStyle(deletedStyle, start, end) }
}

/** Begrenzt einen Bereich auf den Text; `null`, wenn nichts uebrig bleibt. */
private fun DiffSpan.clampTo(length: Int): Pair<Int, Int>? {
    val start = this.start.coerceIn(0, length)
    val end = this.end.coerceIn(start, length)
    return if (end > start) start to end else null
}
