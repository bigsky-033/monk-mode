package com.bigsky033.monkmode.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import com.bigsky033.monkmode.R
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppIconTest {
    private val app = RuntimeEnvironment.getApplication()
    private val icon = app.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable

    @Test
    fun `is inside the circle that every launcher shows`() = assertInsideCircle(icon.foreground)

    @Test
    fun `the themed icon is inside the circle that every launcher shows`() =
        assertInsideCircle(assertNotNull(icon.monochrome))

    @Test
    fun `the eyes and the beak can be seen in the themed icon`() {
        val picture = draw(assertNotNull(icon.monochrome))

        assertEquals(listOf(0, 0, 0), listOf(LEFT_EYE, RIGHT_EYE, BEAK).map { picture.alphaAt(it) })
        assertEquals(255, picture.alphaAt(BETWEEN_EYE_AND_BEAK))
    }

    private fun assertInsideCircle(layer: Drawable) {
        val picture = draw(layer)
        val pixels = (0 until SIZE).flatMap { x -> (0 until SIZE).map { y -> x to y } }
        val drawn = pixels.filter { picture.alphaAt(it) > 0 }

        assertTrue(drawn.isNotEmpty())
        val farthest = drawn.maxOf { (x, y) -> hypot(x + 0.5 - SIZE / 2, y + 0.5 - SIZE / 2) }
        assertTrue(farthest <= CIRCLE / 2, "The farthest point is $farthest away from the middle")
    }

    private fun draw(layer: Drawable): Bitmap {
        val picture = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        layer.setBounds(0, 0, SIZE, SIZE)
        layer.draw(Canvas(picture))
        return picture
    }

    private fun Bitmap.alphaAt(point: Pair<Int, Int>) =
        Color.alpha(getPixel(point.first, point.second))

    private companion object {
        /** An icon is 108 dp wide, and each launcher cuts out its own shape. The circle of 66 dp is in all of them. */
        const val SIZE = 1080
        const val CIRCLE = 660.0

        val LEFT_EYE = 473 to 457
        val RIGHT_EYE = 607 to 457
        val BEAK = 540 to 463
        val BETWEEN_EYE_AND_BEAK = 508 to 457
    }
}
