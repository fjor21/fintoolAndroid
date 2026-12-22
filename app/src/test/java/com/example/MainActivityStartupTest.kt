package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.SpanishStrings
import com.example.ui.i18n.stringsFor
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityStartupTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `main activity launches and renders auth screen without ClassFormatError`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").assertExists()
        composeRule.onNodeWithTag("language_toggle_pill").assertIsDisplayed()
        assertSame(SpanishStrings, stringsFor(AppLanguage.ES))
        assertSame(EnglishStrings, stringsFor(AppLanguage.EN))
    }

    @Test
    fun `language toggle switches between Spanish and English strings cleanly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_option_en").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(EnglishStrings.authHeadline).assertExists()

        composeRule.onNodeWithTag("lang_option_es").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(SpanishStrings.authHeadline).assertExists()
    }
}
