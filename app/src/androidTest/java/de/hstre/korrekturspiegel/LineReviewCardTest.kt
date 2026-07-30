package de.hstre.korrekturspiegel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.hstre.korrekturspiegel.domain.model.NormalizedRect
import de.hstre.korrekturspiegel.domain.model.OcrLine
import de.hstre.korrekturspiegel.domain.model.OcrUncertainty
import de.hstre.korrekturspiegel.ui.review.LineReviewCard
import de.hstre.korrekturspiegel.ui.review.LineReviewTags
import de.hstre.korrekturspiegel.ui.theme.KorrekturspiegelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI-Tests der Zeilenkarte in der OCR-Pruefansicht.
 *
 * Diese Tests brauchen ein Geraet oder einen Emulator
 * (`./gradlew connectedDebugAndroidTest`).
 *
 * Bewusst die stabilen (v1) Test-Regeln: die neueren `...junit4.v2`-Varianten
 * verwenden einen anderen Coroutine-Dispatcher und koennen zusaetzliche
 * Synchronisierung verlangen. Ein Wechsel wird erst vorgenommen, wenn die Tests
 * auf einem Geraet gegengeprueft werden koennen.
 */
@RunWith(AndroidJUnit4::class)
class LineReviewCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val line = OcrLine(
        id = "zeile-1",
        originalText = "Ich wahr gestern im Kino",
        editedText = "Ich wahr gestern im Kino",
        boundingBox = NormalizedRect(0.1f, 0.1f, 0.9f, 0.14f),
        uncertainties = listOf(
            OcrUncertainty(4, 8, alternatives = listOf("wahr", "war"), confidence = 0.62f),
        ),
    )

    private fun setCard(
        current: OcrLine = line,
        isFirst: Boolean = false,
        isLast: Boolean = false,
        onTextChanged: (String) -> Unit = {},
        onSplit: (Int) -> Unit = {},
        onDelete: () -> Unit = {},
        onMergeUp: () -> Unit = {},
        onMergeDown: () -> Unit = {},
        onInsertEmpty: () -> Unit = {},
    ) {
        composeRule.setContent {
            KorrekturspiegelTheme {
                LineReviewCard(
                    line = current,
                    lineNumber = 1,
                    isFirst = isFirst,
                    isLast = isLast,
                    pageBitmap = null,
                    onTextChanged = onTextChanged,
                    onMergeUp = onMergeUp,
                    onMergeDown = onMergeDown,
                    onSplit = onSplit,
                    onDelete = onDelete,
                    onInsertEmpty = onInsertEmpty,
                )
            }
        }
    }

    @Test
    fun zeigtErkanntenTextUndMoeglicheLesarten() {
        setCard()

        composeRule.onNodeWithText("Ich wahr gestern im Kino").assertIsDisplayed()
        composeRule.onNodeWithText("Mögliche Lesarten: wahr | war").assertIsDisplayed()
    }

    @Test
    fun zeileKannBearbeitetWerden() {
        var saved: String? = null
        setCard(onTextChanged = { saved = it })

        composeRule.onNodeWithTag(LineReviewTags.EDIT_BUTTON).performClick()
        composeRule.onNodeWithTag(LineReviewTags.TEXT_FIELD).performTextClearance()
        composeRule.onNodeWithTag(LineReviewTags.TEXT_FIELD)
            .performTextInput("Ich war gestern im Kino")
        composeRule.onNodeWithTag(LineReviewTags.APPLY_BUTTON).performClick()

        assertEquals("Ich war gestern im Kino", saved)
    }

    @Test
    fun abbrechenVerwirftDieAenderung() {
        var saved: String? = null
        setCard(onTextChanged = { saved = it })

        composeRule.onNodeWithTag(LineReviewTags.EDIT_BUTTON).performClick()
        composeRule.onNodeWithTag(LineReviewTags.TEXT_FIELD).performTextInput("XYZ")
        composeRule.onNodeWithTag(LineReviewTags.CANCEL_BUTTON).performClick()

        assertEquals(null, saved)
        composeRule.onNodeWithText("Ich wahr gestern im Kino").assertIsDisplayed()
    }

    @Test
    fun teilenMeldetDieCursorposition() {
        var splitAt: Int? = null
        setCard(onSplit = { splitAt = it })

        composeRule.onNodeWithTag(LineReviewTags.EDIT_BUTTON).performClick()
        // Der Cursor steht beim Oeffnen am Textende; dort waere eine Haelfte leer.
        composeRule.onNodeWithTag(LineReviewTags.SPLIT_BUTTON).assertIsNotEnabled()

        composeRule.onNodeWithTag(LineReviewTags.TEXT_FIELD)
            .performTextInputSelection(TextRange(8))
        composeRule.onNodeWithTag(LineReviewTags.SPLIT_BUTTON).assertIsEnabled()
        composeRule.onNodeWithTag(LineReviewTags.SPLIT_BUTTON).performClick()

        assertEquals(8, splitAt)
    }

    @Test
    fun zeilenoperationenSindErreichbar() {
        val geklickt = mutableListOf<String>()
        setCard(
            onDelete = { geklickt += "loeschen" },
            onInsertEmpty = { geklickt += "leer" },
            onMergeDown = { geklickt += "unten" },
        )

        composeRule.onNodeWithTag(LineReviewTags.ACTIONS_TOGGLE).performClick()
        composeRule.onNodeWithTag(LineReviewTags.MERGE_DOWN_BUTTON).performClick()
        composeRule.onNodeWithTag(LineReviewTags.INSERT_EMPTY_BUTTON).performClick()
        composeRule.onNodeWithTag(LineReviewTags.DELETE_BUTTON).performClick()

        assertTrue(geklickt.containsAll(listOf("unten", "leer", "loeschen")))
    }

    @Test
    fun verbindenIstAmSeitenrandGesperrt() {
        setCard(isFirst = true, isLast = false)

        composeRule.onNodeWithTag(LineReviewTags.ACTIONS_TOGGLE).performClick()
        composeRule.onNodeWithTag(LineReviewTags.MERGE_UP_BUTTON).assertIsNotEnabled()
        composeRule.onNodeWithTag(LineReviewTags.MERGE_DOWN_BUTTON).assertIsEnabled()
    }

    @Test
    fun leereZeileWirdAusgewiesen() {
        setCard(current = line.copy(editedText = "", uncertainties = emptyList()))

        composeRule.onNodeWithText("(leere Zeile)").assertIsDisplayed()
    }
}
