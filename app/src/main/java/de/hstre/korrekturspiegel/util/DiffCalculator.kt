package de.hstre.korrekturspiegel.util

/** Ein Zeichenbereich `[start, end)` innerhalb eines Textes. */
data class DiffSpan(val start: Int, val end: Int) {
    val length: Int get() = end - start
}

/**
 * Ergebnis eines Zeilenvergleichs.
 *
 * [insertedSpans] zeigt auf [correctedText] und markiert, was neu ist oder
 * ersetzt wurde — im Ausdruck und in der Oberflaeche rot.
 * [deletedSpans] zeigt auf [originalText] und markiert, was wegfaellt —
 * optional rot durchgestrichen.
 */
data class LineDiff(
    val originalText: String,
    val correctedText: String,
    val insertedSpans: List<DiffSpan> = emptyList(),
    val deletedSpans: List<DiffSpan> = emptyList(),
) {
    val hasChanges: Boolean get() = insertedSpans.isNotEmpty() || deletedSpans.isNotEmpty()
}

/**
 * Vergleicht Transkription und Korrektur **lokal**.
 *
 * Die Spezifikation verlangt das ausdruecklich (Abschnitt 11): auf die
 * Indizes, die ein Modell mitliefert, wird sich nicht verlassen. Der sichtbare
 * Unterschied wird aus den beiden Texten selbst berechnet.
 *
 * Zweistufig:
 * 1. tokenbasiert — Woerter, Leerzeichenfolgen und einzelne Satzzeichen sind
 *    je ein Token,
 * 2. innerhalb ersetzter Stellen zusaetzlich zeichenbasiert, damit bei
 *    "wahr" → "war" nur das geaenderte Zeichen rot wird und nicht das ganze
 *    Wort.
 *
 * Es werden **keine** Zeilenumbrueche eingefuegt: der Vergleich veraendert den
 * Text nicht, er markiert ihn nur.
 */
object DiffCalculator {

    /** Ein Token samt seiner Lage im Ausgangstext. */
    data class Token(val text: String, val start: Int, val end: Int)

    fun diff(originalText: String, correctedText: String): LineDiff {
        if (originalText == correctedText) {
            return LineDiff(originalText, correctedText)
        }

        val originalTokens = tokenize(originalText)
        val correctedTokens = tokenize(correctedText)
        val operations = alignment(
            originalTokens.map { it.text },
            correctedTokens.map { it.text },
        )

        val inserted = mutableListOf<DiffSpan>()
        val deleted = mutableListOf<DiffSpan>()

        var index = 0
        while (index < operations.size) {
            val operation = operations[index]
            if (operation is Operation.Equal) {
                index++
                continue
            }

            // Zusammenhaengenden Block aus Loeschungen und Einfuegungen sammeln;
            // beides zusammen ist eine Ersetzung.
            val deletedTokens = mutableListOf<Token>()
            val insertedTokens = mutableListOf<Token>()
            while (index < operations.size && operations[index] !is Operation.Equal) {
                when (val current = operations[index]) {
                    is Operation.Delete -> deletedTokens += originalTokens[current.index]
                    is Operation.Insert -> insertedTokens += correctedTokens[current.index]
                    is Operation.Equal -> Unit
                }
                index++
            }

            val deletedRange = deletedTokens.range()
            val insertedRange = insertedTokens.range()
            val deletedPart = deletedRange?.let { originalText.substring(it.start, it.end) } ?: ""
            val insertedPart = insertedRange?.let { correctedText.substring(it.start, it.end) } ?: ""

            // Zeichenweiser Vergleich innerhalb der Ersetzung.
            val character = characterDiff(deletedPart, insertedPart)
            deletedRange?.let { base ->
                deleted += character.first.map { DiffSpan(base.start + it.start, base.start + it.end) }
            }
            insertedRange?.let { base ->
                inserted += character.second.map { DiffSpan(base.start + it.start, base.start + it.end) }
            }
        }

        return LineDiff(
            originalText = originalText,
            correctedText = correctedText,
            insertedSpans = merge(inserted),
            deletedSpans = merge(deleted),
        )
    }

    /**
     * Zerlegt einen Text in Tokens: zusammenhaengende Buchstaben- und
     * Ziffernfolgen, zusammenhaengende Leerraumfolgen und jedes weitere
     * Zeichen (typischerweise Satzzeichen) einzeln.
     */
    fun tokenize(text: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0
        while (index < text.length) {
            val start = index
            val current = text[index]
            when {
                current.isLetterOrDigit() -> {
                    while (index < text.length && text[index].isLetterOrDigit()) index++
                }

                current.isWhitespace() -> {
                    while (index < text.length && text[index].isWhitespace()) index++
                }

                else -> index++
            }
            tokens += Token(text.substring(start, index), start, index)
        }
        return tokens
    }

    private sealed interface Operation {
        data class Equal(val originalIndex: Int, val correctedIndex: Int) : Operation
        data class Delete(val index: Int) : Operation
        data class Insert(val index: Int) : Operation
    }

    /**
     * Laengste gemeinsame Teilfolge, daraus die Folge der Operationen.
     *
     * Zeilen sind kurz, deshalb genuegt die einfache Tabellenberechnung.
     */
    private fun <T> alignment(a: List<T>, b: List<T>): List<Operation> {
        val lengths = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) {
            for (j in b.indices.reversed()) {
                lengths[i][j] = if (a[i] == b[j]) {
                    lengths[i + 1][j + 1] + 1
                } else {
                    maxOf(lengths[i + 1][j], lengths[i][j + 1])
                }
            }
        }

        val operations = mutableListOf<Operation>()
        var i = 0
        var j = 0
        while (i < a.size && j < b.size) {
            when {
                a[i] == b[j] -> {
                    operations += Operation.Equal(i, j)
                    i++
                    j++
                }
                // Bei Gleichstand zuerst loeschen, dann einfuegen: so stehen
                // Loeschung und Einfuegung derselben Stelle nebeneinander und
                // werden als Ersetzung erkannt.
                lengths[i + 1][j] >= lengths[i][j + 1] -> {
                    operations += Operation.Delete(i)
                    i++
                }

                else -> {
                    operations += Operation.Insert(j)
                    j++
                }
            }
        }
        while (i < a.size) operations += Operation.Delete(i++)
        while (j < b.size) operations += Operation.Insert(j++)
        return operations
    }

    /**
     * Zeichenweiser Vergleich zweier Textstuecke.
     *
     * @return geloeschte Bereiche in [from] und eingefuegte Bereiche in [to],
     *   jeweils relativ zum uebergebenen Textstueck.
     */
    fun characterDiff(from: String, to: String): Pair<List<DiffSpan>, List<DiffSpan>> {
        if (from.isEmpty() && to.isEmpty()) return emptyList<DiffSpan>() to emptyList()
        if (from.isEmpty()) return emptyList<DiffSpan>() to listOf(DiffSpan(0, to.length))
        if (to.isEmpty()) return listOf(DiffSpan(0, from.length)) to emptyList()

        val operations = alignment(from.toList(), to.toList())
        val deleted = mutableListOf<DiffSpan>()
        val inserted = mutableListOf<DiffSpan>()
        for (operation in operations) {
            when (operation) {
                is Operation.Equal -> Unit
                is Operation.Delete -> deleted += DiffSpan(operation.index, operation.index + 1)
                is Operation.Insert -> inserted += DiffSpan(operation.index, operation.index + 1)
            }
        }
        return merge(deleted) to merge(inserted)
    }

    /** Fasst benachbarte und ueberlappende Bereiche zusammen. */
    fun merge(spans: List<DiffSpan>): List<DiffSpan> {
        val valid = spans.filter { it.end > it.start }.sortedWith(compareBy({ it.start }, { it.end }))
        if (valid.size <= 1) return valid
        val merged = mutableListOf<DiffSpan>()
        var current = valid.first()
        for (next in valid.drop(1)) {
            current = if (next.start <= current.end) {
                DiffSpan(current.start, maxOf(current.end, next.end))
            } else {
                merged += current
                next
            }
        }
        merged += current
        return merged
    }

    private fun List<Token>.range(): DiffSpan? =
        if (isEmpty()) null else DiffSpan(first().start, last().end)
}
