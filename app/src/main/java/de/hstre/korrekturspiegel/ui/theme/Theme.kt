package de.hstre.korrekturspiegel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Farben mit fester Bedeutung. Sie gelten in der Oberflaeche **und** ab
 * Meilenstein 2 im Ausdruck gleich, damit der Lehrer nichts umlernen muss:
 *
 * - Textfarbe: normaler, sicher erkannter Text
 * - blau: unsichere Erkennung
 * - rot: Korrekturvorschlag (ab Meilenstein 3)
 * - hellgrau: Hilfsangaben wie Zeilennummern
 */
data class KorrekturFarben(
    val text: Color,
    val unsicher: Color,
    val unsicherHintergrund: Color,
    val korrektur: Color,
    val hilfsangabe: Color,
) {
    companion object {
        /** Verbindliche Farben des Ausdrucks (immer auf weissem Papier). */
        val Druck = KorrekturFarben(
            text = Color(0xFF000000),
            unsicher = Color(0xFF1257A6),
            unsicherHintergrund = Color(0x141257A6),
            korrektur = Color(0xFFC62828),
            hilfsangabe = Color(0xFFB0B6BF),
        )

        val Hell = Druck.copy(
            text = Color(0xFF14181F),
            unsicherHintergrund = Color(0x1A1257A6),
        )

        val Dunkel = KorrekturFarben(
            text = Color(0xFFE6E9ED),
            unsicher = Color(0xFF7FB4EA),
            unsicherHintergrund = Color(0x2E7FB4EA),
            korrektur = Color(0xFFEF9A9A),
            hilfsangabe = Color(0xFF7C848F),
        )
    }
}

private val LocalKorrekturFarben = staticCompositionLocalOf { KorrekturFarben.Hell }

/** Zugriff auf die bedeutungstragenden Farben im aktuellen Theme. */
val korrekturFarben: KorrekturFarben
    @Composable
    @ReadOnlyComposable
    get() = LocalKorrekturFarben.current

private val LightColors = lightColorScheme(
    primary = Color(0xFF2C5A87),
    onPrimary = Color.White,
    secondary = Color(0xFF4A6572),
    background = Color(0xFFF7F6F3),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14181F),
    error = Color(0xFFC62828),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9EC5E8),
    onPrimary = Color(0xFF10293F),
    secondary = Color(0xFFB2C6CF),
    background = Color(0xFF14171A),
    surface = Color(0xFF1C2024),
    error = Color(0xFFEF9A9A),
)

@Composable
fun KorrekturspiegelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalKorrekturFarben provides if (darkTheme) KorrekturFarben.Dunkel else KorrekturFarben.Hell,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
