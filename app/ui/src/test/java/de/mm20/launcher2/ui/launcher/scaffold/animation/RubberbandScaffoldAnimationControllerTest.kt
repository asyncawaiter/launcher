package de.mm20.launcher2.ui.launcher.scaffold.animation

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Velocity
import de.mm20.launcher2.ui.launcher.scaffold.Gesture
import de.mm20.launcher2.ui.launcher.scaffold.ScaffoldPage
import org.junit.Assert.assertEquals
import org.junit.Test

class RubberbandScaffoldAnimationControllerTest {

    private val controller = RubberbandScaffoldAnimationController(
        rubberbandThreshold = 100f,
        velocityThreshold = 200f,
    )
    private val viewport = Size(1080f, 2400f)

    @Test
    fun `horizontal offset does not affect vertical SwipeDown progress`() {
        val progress = controller.calculateProgress(
            direction = Gesture.SwipeDown,
            offset = Offset3D(x = -120f, y = 0f),
            currentPage = ScaffoldPage.Secondary,
            size = viewport,
        )
        assertEquals(1f, progress, 0.0001f)
    }

    @Test
    fun `vertical offset does not affect horizontal SwipeLeft progress`() {
        val progress = controller.calculateProgress(
            direction = Gesture.SwipeLeft,
            offset = Offset3D(x = 0f, y = 120f),
            currentPage = ScaffoldPage.Secondary,
            size = viewport,
        )
        assertEquals(1f, progress, 0.0001f)
    }

    @Test
    fun `horizontal fling velocity cannot toggle vertical SwipeDown page`() {
        val target = controller.calculateTargetPage(
            direction = Gesture.SwipeDown,
            offset = Offset3D(x = -150f, y = 0f),
            velocity = Velocity(x = -3500f, y = 0f),
            currentPage = ScaffoldPage.Secondary,
            size = viewport,
        )
        assertEquals(ScaffoldPage.Secondary, target)
    }

    @Test
    fun `vertical drag over threshold still toggles SwipeDown page`() {
        val target = controller.calculateTargetPage(
            direction = Gesture.SwipeDown,
            offset = Offset3D(x = 0f, y = 110f),
            velocity = Velocity.Zero,
            currentPage = ScaffoldPage.Home,
            size = viewport,
        )
        assertEquals(ScaffoldPage.Secondary, target)
    }
}
