package de.hstre.korrekturspiegel

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.hstre.korrekturspiegel.ui.KorrekturspiegelNavHost
import de.hstre.korrekturspiegel.ui.settings.TAG_CLOUD_KEY_FIELD
import de.hstre.korrekturspiegel.ui.settings.TAG_CONFIDENCE_SLIDER
import de.hstre.korrekturspiegel.ui.theme.KorrekturspiegelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI-Tests der Navigation und der Bildschirme aus Meilenstein 1.
 *
 * Brauchen ein Geraet oder einen Emulator
 * (`./gradlew connectedDebugAndroidTest`).
 *
 * Bewusst die stabilen (v1) Test-Regeln: die neueren `...junit4.v2`-Varianten
 * verwenden einen anderen Coroutine-Dispatcher und koennen zusaetzliche
 * Synchronisierung verlangen. Ein Wechsel wird erst vorgenommen, wenn die Tests
 * auf einem Geraet gegengeprueft werden koennen.
 */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun startApp() {
        composeRule.setContent {
            KorrekturspiegelTheme { KorrekturspiegelNavHost() }
        }
    }

    @Test
    fun startbildschirmZeigtDieHauptaktionen() {
        startApp()

        composeRule.onNodeWithText("Neue Arbeit").assertIsDisplayed()
        composeRule.onNodeWithText("Einstellungen").assertIsDisplayed()
        composeRule.onNodeWithText("Alle temporären Daten löschen").assertIsDisplayed()
    }

    @Test
    fun scanBildschirmBietetScanUndGalerieimport() {
        startApp()

        composeRule.onNodeWithText("Neue Arbeit").performClick()

        composeRule.onNodeWithText("Dokument scannen").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("Aus Galerie").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun einstellungenZeigenDenSchwellenwertRegler() {
        startApp()

        composeRule.onNodeWithText("Einstellungen").performClick()

        composeRule.onNodeWithTag(TAG_CONFIDENCE_SLIDER).assertIsDisplayed()
        composeRule.onNodeWithText("Standard (75 %)").performClick()
        composeRule.onNodeWithText("Schwelle: 75 %").assertIsDisplayed()
    }

    @Test
    fun loeschbestaetigungWirdAbgefragt() {
        startApp()

        composeRule.onNodeWithText("Alle temporären Daten löschen").performClick()

        composeRule.onNodeWithText("Alle temporären Daten löschen?").assertIsDisplayed()
        composeRule.onNodeWithText("Abbrechen").performClick()
    }

    @Test
    fun cloudVisionIstNichtDerStandardUndOhneSchluesselKenntlich() {
        startApp()

        composeRule.onNodeWithText("Einstellungen").performClick()

        // Standard ist die lokale Erkennung; das Schluesselfeld ist vorhanden,
        // aber es ist kein Schluessel hinterlegt.
        composeRule.onNodeWithText("Kein Schlüssel hinterlegt.").assertIsDisplayed()
        composeRule.onNodeWithTag(TAG_CLOUD_KEY_FIELD).assertIsDisplayed()
    }

    @Test
    fun zurueckFuehrtZumStartbildschirm() {
        startApp()

        composeRule.onNodeWithText("Einstellungen").performClick()
        composeRule.onNodeWithTag(TAG_CONFIDENCE_SLIDER).assertIsDisplayed()

        composeRule.onNodeWithText("Zurück").performClick()

        composeRule.onNodeWithText("Neue Arbeit").assertIsDisplayed()
    }
}
