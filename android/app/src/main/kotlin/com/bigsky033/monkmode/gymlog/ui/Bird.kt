package com.bigsky033.monkmode.gymlog.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import com.bigsky033.monkmode.R

enum class BirdPose(@param:DrawableRes val drawing: Int) {
    Awake(R.drawable.bird_awake),
    Asleep(R.drawable.bird_asleep),
    Cheering(R.drawable.bird_cheering)
}

/** A friendly touch, and nothing else: it cannot be tapped, taps go through it, and a screen reader skips it. */
@Composable
fun Bird(pose: BirdPose, modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    // Not in `values-night`, because that can follow the phone while the app has another theme
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val image = remember(pose, resources, isDark) {
        val colors = resources.newTheme()
        colors.applyStyle(if (isDark) R.style.Bird_Dark else R.style.Bird_Light, true)
        ImageVector.vectorResource(colors, resources, pose.drawing)
    }
    Image(
        painter = rememberVectorPainter(image),
        contentDescription = null,
        modifier = modifier.semantics {
            hideFromAccessibility()
            testTag = pose.name
        }
    )
}
