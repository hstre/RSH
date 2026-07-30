package de.hstre.korrekturspiegel.data.ocr

/**
 * Kuenstliche Beispielzeilen einer deutschen Schuelerarbeit.
 *
 * Bewusst mit typischen Fehlern (Rechtschreibung, Gross-/Kleinschreibung,
 * fehlende Kommata) — sie dienen ab Meilenstein 3 als Testfall fuer die
 * Korrektur. In Meilenstein 1 werden sie **nicht** korrigiert, sondern nur
 * transkribiert und dargestellt.
 *
 * Es handelt sich um erfundene Saetze ohne Bezug zu realen Personen.
 */
object SampleStudentText {

    /** Zeilen in der Reihenfolge, in der sie auf der Seite stehen. */
    val LINES: List<String> = listOf(
        "Mein schönstes Ferienerlebnis",
        "Ich wahr gestern im Kino und sah",
        "ein Film über einen Hund der ein",
        "Haus bewachte. Der Film hies",
        "\"Der treue Wächter\" und war sehr",
        "spannend. Als das Licht ausging",
        "wurde es ganz still im Saal.",
        "Meine Schwester hatte angst",
        "aber ich nicht. Danach gingen",
        "wir noch ein eis essen.",
    )

    /**
     * Indizes der Zeilen, in denen die Attrappe eine unsichere Stelle meldet,
     * jeweils mit dem betroffenen Teilwort und Alternativen.
     */
    val UNCERTAIN_SPANS: Map<Int, UncertainSample> = mapOf(
        1 to UncertainSample(word = "wahr", alternatives = listOf("wahr", "war"), confidence = 0.62f),
        3 to UncertainSample(word = "hies", alternatives = listOf("hies", "hieß"), confidence = 0.58f),
        7 to UncertainSample(word = "angst", alternatives = listOf("angst", "Angst"), confidence = 0.71f),
    )

    data class UncertainSample(
        val word: String,
        val alternatives: List<String>,
        val confidence: Float,
    )
}
