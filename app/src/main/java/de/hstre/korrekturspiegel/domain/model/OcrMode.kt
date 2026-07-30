package de.hstre.korrekturspiegel.domain.model

/** Auswaehlbarer Erkennungsmodus. */
enum class OcrMode {
    /** Lokale Erkennung mit ML Kit. Standard, offline, ohne Konto. */
    LOCAL,

    /** Cloud Vision. Überträgt das Seitenbild an Google (EU-Endpunkt). */
    CLOUD_VISION,
    ;

    val label: String
        get() = when (this) {
            LOCAL -> "Lokal (ML Kit)"
            CLOUD_VISION -> "Cloud Vision"
        }

    val transfersImage: Boolean get() = this == CLOUD_VISION

    companion object {
        fun fromName(name: String?): OcrMode =
            entries.firstOrNull { it.name == name } ?: LOCAL
    }
}
