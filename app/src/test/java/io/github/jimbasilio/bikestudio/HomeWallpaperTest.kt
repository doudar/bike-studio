package io.github.jimbasilio.bikestudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWallpaperTest {
    @Test
    fun `original defaults and reset keep solid cards and the moving flywheel`() {
        val original = HomeAppearance()
        assertEquals(HomeWallpaper.CLASSIC, original.wallpaper)
        assertFalse(original.glass)
        assertTrue(original.flywheel)
        assertTrue(original.copy(wallpaper = HomeWallpaper.COAST).glass)
    }

    @Test
    fun `explicit finish and wheel choices survive scene changes`() {
        val solid = HomeAppearance(glassOverride = false, flywheel = false)
        val glass = HomeAppearance(glassOverride = true)
        for (wallpaper in HomeWallpaper.entries) {
            assertFalse(solid.copy(wallpaper = wallpaper).glass)
            assertFalse(solid.copy(wallpaper = wallpaper).flywheel)
            assertTrue(glass.copy(wallpaper = wallpaper).glass)
            assertTrue(glass.copy(wallpaper = wallpaper).flywheel)
        }
    }

    @Test
    fun `existing installs and unknown preferences keep the original flywheel`() {
        for (id in listOf(null, "", "unavailable", "classic")) {
            assertEquals(HomeWallpaper.CLASSIC, HomeWallpaper.fromId(id))
        }
        assertNull(HomeWallpaper.CLASSIC.image)
    }

    @Test
    fun `saved choices identify local scenes independently of picker order`() {
        val scenes = mapOf(
            "canyon" to R.drawable.canyon_highway,
            "alpine" to R.drawable.alpine_pass,
            "coast" to R.drawable.coast_road,
            "aurora" to R.drawable.northern_lights,
        )
        for ((id, image) in scenes) {
            assertEquals(image, HomeWallpaper.fromId(id).image)
        }
        for (choice in HomeWallpaper.entries) {
            assertEquals(choice, HomeWallpaper.fromId(choice.id))
        }
    }
}
