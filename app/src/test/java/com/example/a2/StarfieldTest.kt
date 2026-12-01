package com.example.a2

import com.example.a2.ui.theme.STAR_MAX
import com.example.a2.ui.theme.makeStars
import com.example.a2.ui.theme.starAlpha
import com.example.a2.ui.theme.starX
import com.example.a2.ui.theme.starY
import com.example.a2.ui.theme.starsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The slow starry-snow background behind the whole app: the same stars every launch, all of them small, faint and slow, always inside the screen.
 * (The desktop project carries the same file, tests it more fully, and fails if the two copies ever differ.)
 */
class StarfieldTest {
    private val stars = makeStars()

    @Test fun theSameStarsEveryLaunch() {
        assertEquals(makeStars(), makeStars())
        assertEquals(STAR_MAX, stars.size)
    }

    @Test fun everyStarIsSlowSmallAndFaint() {
        stars.forEach { s ->
            assertTrue("slow: ${s.fall}", s.fall in 0.003f..0.03f)
            assertTrue("small: ${s.radiusDp}", s.radiusDp in 0.8f..3.2f)
            assertTrue("faint: ${s.alpha}", s.alpha in 0.25f..0.9f)
        }
        // The quickest flake takes at least half a minute to cross the screen: slow motion.
        assertTrue(1f / stars.maxOf { it.fall } >= 30f)
    }

    @Test fun theyStayInsideTheScreenWhateverTheTime() {
        stars.forEach { s ->
            listOf(0f, 1f, 59.9f, 3600f, 86_400f).forEach { t ->
                assertTrue(starX(s, t) in 0f..1f)
                assertTrue(starY(s, t) in 0f..1f)
                assertTrue(starAlpha(s, t) in 0f..1f)
            }
        }
    }

    @Test fun aPhoneShowsAboutFiftyStars() {
        assertEquals(48, starsFor(360f, 800f))
        assertEquals(STAR_MAX, starsFor(1400f, 900f))
    }

    @Test fun everyStarIsInAnotherPlaceAFewSecondsLater() {
        // What the screen draws is plain maths of the time: a few seconds on, every flake has moved, so a moving background really does look different.
        val moved = stars.count { s -> starY(s, 0f) != starY(s, 5f) }
        assertEquals("every star falls", stars.size, moved)
    }

    /**
     * The stars stood still for weeks on the real phone because the app asked Android whether battery saver was on (it always is on this phone) and, if so, froze them. MainActivity must
     * never ask: it draws the stars moving, always. (The activity cannot be started in a unit test, so this reads its source.)
     */
    @Test fun theAppNeverFreezesTheStarsForBatterySaverOrAnimationSettings() {
        val source = java.io.File("src/main/java/com/example/a2/MainActivity.kt").readText()
        assertTrue("the activity draws the stars", "StarfieldBackground(" in source)
        assertTrue("always moving", "StarfieldBackground(animate = true)" in source)
        assertTrue("no battery-saver check", "isPowerSaveMode" !in source && "PowerManager" !in source)
        assertTrue("no animation-scale check", "ANIMATOR_DURATION_SCALE" !in source)
    }
}
