package de.hstre.korrekturspiegel.domain.ocr

import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty

/**
 * Reine Operationen auf einer [OcrPage] fuer die manuelle Nachbearbeitung der
 * Transkription.
 *
 * Alle Funktionen liefern eine neue Seite zurueck und lassen die Eingabe
 * unveraendert. Unbekannte Zeilen-Ids fuehren zu einem unveraenderten
 * Ergebnis, nicht zu einer Ausnahme — die Oberflaeche kann so ohne
 * Sonderfaelle arbeiten.
 *
 * Wichtig: Diese Operationen aendern nur [OcrLine.editedText]. Der von der
 * Engine gelieferte [OcrLine.originalText] bleibt erhalten, damit spaeter
 * nachvollziehbar ist, was die Erkennung geliefert hat und was der Nutzer
 * geaendert hat.
 */
object LineEditor {

    /** Zeichen, mit dem beim Verbinden zweier Zeilen getrennt wird. */
    private const val JOIN_SEPARATOR = " "

    /**
     * Setzt den Text einer Zeile auf [newText] und markiert sie als vom Nutzer
     * bestaetigt.
     *
     * Die Unsicherheitsmarkierungen werden geloescht: der Nutzer hat die Stelle
     * gelesen und entschieden, eine blaue Markierung waere danach irrefuehrend.
     */
    fun updateText(page: OcrPage, lineId: String, newText: String): OcrPage =
        mapLine(page, lineId) { line ->
            line.copy(
                editedText = newText,
                uncertainties = emptyList(),
                manuallyConfirmed = true,
            )
        }

    /** Markiert eine Zeile als geprueft, ohne den Text zu aendern. */
    fun confirm(page: OcrPage, lineId: String): OcrPage =
        mapLine(page, lineId) { it.copy(manuallyConfirmed = true) }

    /** Loescht eine Zeile. */
    fun delete(page: OcrPage, lineId: String): OcrPage {
        if (page.lines.none { it.id == lineId }) return page
        return page.copy(lines = page.lines.filterNot { it.id == lineId })
    }

    /**
     * Verbindet die Zeile [lineId] mit der unmittelbar darueberliegenden Zeile.
     * Ergebnis ist eine Zeile mit der Id der oberen Zeile.
     */
    fun mergeWithPrevious(page: OcrPage, lineId: String): OcrPage {
        val index = page.lines.indexOfFirst { it.id == lineId }
        if (index <= 0) return page
        return mergeAt(page, index - 1)
    }

    /**
     * Verbindet die Zeile [lineId] mit der unmittelbar darunterliegenden Zeile.
     * Ergebnis ist eine Zeile mit der Id der oberen Zeile.
     */
    fun mergeWithNext(page: OcrPage, lineId: String): OcrPage {
        val index = page.lines.indexOfFirst { it.id == lineId }
        if (index < 0 || index >= page.lines.lastIndex) return page
        return mergeAt(page, index)
    }

    private fun mergeAt(page: OcrPage, upperIndex: Int): OcrPage {
        val upper = page.lines[upperIndex]
        val lower = page.lines[upperIndex + 1]

        val upperText = upper.editedText
        val lowerText = lower.editedText
        val separator = when {
            upperText.isEmpty() || lowerText.isEmpty() -> ""
            upperText.last().isWhitespace() || lowerText.first().isWhitespace() -> ""
            else -> JOIN_SEPARATOR
        }
        val offset = upperText.length + separator.length

        val merged = OcrLine(
            id = upper.id,
            originalText = joinOriginal(upper.originalText, lower.originalText),
            editedText = upperText + separator + lowerText,
            boundingBox = upper.boundingBox.union(lower.boundingBox),
            uncertainties = UncertaintyDetector.merge(
                upper.uncertainties + lower.uncertainties.map { it.shift(offset) },
            ),
            confidence = listOfNotNull(upper.confidence, lower.confidence).minOrNull(),
            manuallyConfirmed = true,
        )

        val lines = page.lines.toMutableList()
        lines[upperIndex] = merged
        lines.removeAt(upperIndex + 1)
        return page.copy(lines = lines)
    }

    private fun joinOriginal(upper: String, lower: String): String = when {
        upper.isEmpty() -> lower
        lower.isEmpty() -> upper
        else -> upper + JOIN_SEPARATOR + lower
    }

    /**
     * Teilt eine Zeile an der Zeichenposition [at] in zwei Zeilen.
     *
     * Die Begrenzungsbox wird **waagerecht** geteilt (obere und untere Haelfte),
     * weil der typische Anwendungsfall zwei handschriftliche Zeilen sind, die
     * die Erkennung zu einer Zeile zusammengefasst hat. Die zweite Zeile
     * erhaelt die Id [newLineId].
     *
     * Positionen ausserhalb von `1 .. text.length - 1` lassen die Seite
     * unveraendert: eine Teilung, bei der eine Haelfte leer bliebe, ist keine
     * Teilung.
     */
    fun split(page: OcrPage, lineId: String, at: Int, newLineId: String): OcrPage {
        val index = page.lines.indexOfFirst { it.id == lineId }
        if (index < 0) return page
        val line = page.lines[index]
        val text = line.editedText
        if (at <= 0 || at >= text.length) return page

        val box = line.boundingBox
        val middle = box.top + box.height / 2f
        val upperBox = NormalizedRect(box.left, box.top, box.right, middle)
        val lowerBox = NormalizedRect(box.left, middle, box.right, box.bottom)

        val upper = line.copy(
            editedText = text.take(at),
            boundingBox = upperBox,
            uncertainties = line.uncertainties.clipTo(0, at),
            manuallyConfirmed = true,
        )
        val lower = OcrLine(
            id = newLineId,
            originalText = "",
            editedText = text.substring(at),
            boundingBox = lowerBox,
            uncertainties = line.uncertainties.clipTo(at, text.length).map { it.shift(-at) },
            confidence = line.confidence,
            manuallyConfirmed = true,
        )

        val lines = page.lines.toMutableList()
        lines[index] = upper
        lines.add(index + 1, lower)
        return page.copy(lines = lines)
    }

    /**
     * Fuegt nach der Zeile [lineId] eine leere Zeile ein.
     *
     * Die neue Begrenzungsbox liegt im Zwischenraum bis zur naechsten Zeile
     * (bzw. direkt unter der letzten Zeile), damit sie im Zeilenband des
     * Ausdrucks spaeter an der richtigen Stelle steht.
     */
    fun insertEmptyLineAfter(page: OcrPage, lineId: String, newLineId: String): OcrPage {
        val index = page.lines.indexOfFirst { it.id == lineId }
        if (index < 0) return page
        val current = page.lines[index]
        val next = page.lines.getOrNull(index + 1)

        val height = current.boundingBox.height.takeIf { it > 0f }
            ?: LineOrdering.medianLineHeight(page.lines).takeIf { it > 0f }
            ?: 0.02f
        val top = current.boundingBox.bottom
        val bottom = when {
            next != null && next.boundingBox.top > top -> next.boundingBox.top
            else -> (top + height).coerceAtMost(1f)
        }

        val inserted = OcrLine(
            id = newLineId,
            originalText = "",
            editedText = "",
            boundingBox = NormalizedRect(
                left = current.boundingBox.left,
                top = top.coerceIn(0f, 1f),
                right = current.boundingBox.right,
                bottom = bottom.coerceIn(0f, 1f),
            ),
            uncertainties = emptyList(),
            confidence = null,
            manuallyConfirmed = true,
        )

        val lines = page.lines.toMutableList()
        lines.add(index + 1, inserted)
        return page.copy(lines = lines)
    }

    private inline fun mapLine(
        page: OcrPage,
        lineId: String,
        transform: (OcrLine) -> OcrLine,
    ): OcrPage {
        val index = page.lines.indexOfFirst { it.id == lineId }
        if (index < 0) return page
        val lines = page.lines.toMutableList()
        lines[index] = transform(lines[index])
        return page.copy(lines = lines)
    }
}

private fun OcrUncertainty.shift(offset: Int): OcrUncertainty =
    copy(start = start + offset, end = end + offset)

/** Beschraenkt Unsicherheitsspannen auf das Fenster `[from, to)`. */
private fun List<OcrUncertainty>.clipTo(from: Int, to: Int): List<OcrUncertainty> =
    mapNotNull { uncertainty ->
        val start = uncertainty.start.coerceIn(from, to)
        val end = uncertainty.end.coerceIn(from, to)
        if (end > start) uncertainty.copy(start = start, end = end) else null
    }
