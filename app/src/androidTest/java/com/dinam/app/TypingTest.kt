package com.dinam.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.ui.design.DfTextField
import com.dinam.app.ui.design.DfTheme
import com.dinam.app.ui.screens.PlainField
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Fast typing must not lose letters: the screen's copy of the text arrives a moment after the letter, and the field used
 * to go back to that older copy ("VitaminD" was saved as "VitminD", Dec 2026 pre-release check).
 */
@RunWith(AndroidJUnit4::class)
class TypingTest {
    @get:Rule val compose = createComposeRule()
    private var value by mutableStateOf("")

    @Before fun manualClock() { compose.mainClock.autoAdvance = false }
    private fun frames() = repeat(4) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
    private fun show(plain: Boolean) {
        compose.setContent { DfTheme { if (plain) PlainField(value, {}, "Name") else DfTextField("Name", value, {}) } }
        frames()
    }
    private val field get() = compose.onNode(hasSetTextAction())
    private fun type(s: String) { field.performTextInput(s); frames() }
    private fun screenSays(s: String) { value = s; frames() }

    private fun lateCopies(plain: Boolean) {
        show(plain)
        type("V"); type("i"); type("t")
        screenSays("V"); field.assertTextContains("Vit")
        type("a"); screenSays("Vit"); field.assertTextContains("Vita")
        screenSays("Vita"); field.assertTextContains("Vita")
        // typed and deleted again before the copies come
        type("x"); field.performTextReplacement("Vita"); frames()
        screenSays("Vitax"); field.assertTextContains("Vita")
        screenSays("Vita"); field.assertTextContains("Vita")
    }
    @Test fun aLateCopyDoesNotUndoTyping() = lateCopies(plain = false)
    @Test fun aLateCopyDoesNotUndoTypingInAPlainField() = lateCopies(plain = true)

    /** A template or loaded data still fills the field at once. */
    @Test fun aNewValueFromTheScreenShowsAtOnce() {
        show(plain = false)
        screenSays("Morning walk"); field.assertTextContains("Morning walk")
        type("s"); screenSays("Morning walks")
        screenSays("Exercise"); field.assertTextContains("Exercise")
    }

    /** What the screen refused (more than 40 letters, a letter in a number) goes away once typing pauses. */
    @Test fun refusedTextGoesAwayAfterAPause() {
        show(plain = false)
        type("5"); screenSays("5"); type("a"); field.assertTextContains("5a")
        compose.mainClock.advanceTimeBy(600); compose.waitForIdle(); frames()
        field.assertTextContains("5")
    }
}
