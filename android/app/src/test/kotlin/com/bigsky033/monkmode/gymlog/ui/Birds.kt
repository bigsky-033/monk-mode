package com.bigsky033.monkmode.gymlog.ui

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag

/** Every bird that has a place on the screen, also where the user would have to scroll to see it. */
fun ComposeTestRule.birds(): List<BirdPose> = BirdPose.entries.filter { pose ->
    onAllNodesWithTag(pose.name).fetchSemanticsNodes().any { it.layoutInfo.isPlaced }
}
