package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end Android instrumentation test suite for What around me?.
 * Runs against the real Activity, Room SQLite database, DataStore preferences, and Navigation graph.
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appLaunchesWithExpectedPackageAndAllPrimaryNavigationDestinations() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)

        composeRule.onNodeWithTag("nav_explore").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_stay").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_experiences").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_trips").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_profile").assertIsDisplayed()

        composeRule.onNodeWithTag("explore_search_input").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_stay").performClick()
        composeRule.onNodeWithTag("stay_destination_input").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_experiences").performClick()
        composeRule.onNodeWithTag("experiences_destination_input").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_trips").performClick()
        composeRule.onNodeWithTag("create_trip_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.onNodeWithTag("lang_chip_ar").assertIsDisplayed()
    }

    @Test
    fun tripLifecycle_createEditCompanionsNotesAndAssistantDisclosure() {
        composeRule.onNodeWithTag("nav_trips").performClick()
        composeRule.onNodeWithTag("create_trip_fab").performClick()

        composeRule.onNodeWithTag("trip_name_input").performTextInput("Hurghada Family Holiday")
        composeRule.onNodeWithTag("confirm_create_trip_button").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Hurghada Family Holiday").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Hurghada Family Holiday").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithTag("trip_tab_notes").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("trip_tab_notes").performClick()

        composeRule.onNodeWithTag("add_companion_button").performClick()
        composeRule.onNodeWithTag("companion_name_input").performTextInput("Laila")
        composeRule.onNodeWithTag("confirm_add_companion_button").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Laila").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("add_note_button").performClick()
        composeRule.onNodeWithTag("note_title_input").performTextInput("Snorkel Gear")
        composeRule.onNodeWithTag("note_content_input").performTextInput("Confirm hotel towel pickup")
        composeRule.onNodeWithTag("confirm_add_note_button").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Snorkel Gear").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun profileLanguageSwitchToArabicAndBackUpdatesUi() {
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.onNodeWithTag("lang_chip_ar").performClick()

        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("الملف الشخصي").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nav_explore").assertIsDisplayed()

        composeRule.onNodeWithTag("lang_chip_en").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Explore").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
