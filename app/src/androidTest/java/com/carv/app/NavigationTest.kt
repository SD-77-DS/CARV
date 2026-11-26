package com.carv.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun canVisitEverySection() {
        Dest.entries.forEach { d ->
            rule.onNodeWithContentDescription(d.label).performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithContentDescription("Home").performClick()
        rule.onNodeWithContentDescription("Settings").assertIsDisplayed()
    }
}
