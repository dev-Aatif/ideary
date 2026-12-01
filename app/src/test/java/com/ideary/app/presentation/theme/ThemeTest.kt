package com.ideary.app.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ideary.app.core.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying the design tokens and Material 3 ColorScheme specifications
 * for Ideary's warm bone light and deep charcoal dark themes.
 */
class ThemeTest {

    @Test
    fun lightColorScheme_hasWarmBoneBackgroundAndSurface() {
        assertEquals("Light background must match warm bone token", BoneLightBackground, LightColorScheme.background)
        assertEquals("Light surface must match warm bone surface token", BoneLightSurface, LightColorScheme.surface)
        assertEquals("Light primary must match warm bone primary token", BoneLightPrimary, LightColorScheme.primary)
        assertEquals("Light onPrimary must be white", BoneLightOnPrimary, LightColorScheme.onPrimary)
        assertNotEquals("Background and onBackground must be distinct", LightColorScheme.background, LightColorScheme.onBackground)
    }

    @Test
    fun darkColorScheme_hasDeepCharcoalBackgroundAndSurface() {
        assertEquals("Dark background must match deep charcoal token", CharcoalDarkBackground, DarkColorScheme.background)
        assertEquals("Dark surface must match deep charcoal surface token", CharcoalDarkSurface, DarkColorScheme.surface)
        assertEquals("Dark primary must match deep charcoal primary token", CharcoalDarkPrimary, DarkColorScheme.primary)
        assertEquals("Dark onPrimary must match deep charcoal onPrimary token", CharcoalDarkOnPrimary, DarkColorScheme.onPrimary)
        assertNotEquals("Background and onBackground must be distinct", DarkColorScheme.background, DarkColorScheme.onBackground)
    }

    @Test
    fun pinnedNoteTokens_areDistinctFromBackgrounds() {
        // Pinned notes use tertiary color accents
        assertNotEquals("Light pinned accent must be distinct from light background", LightColorScheme.background, LightColorScheme.tertiary)
        assertNotEquals("Dark pinned accent must be distinct from dark background", DarkColorScheme.background, DarkColorScheme.tertiary)
        assertEquals("Light tertiary must be warm rust/amber token", BoneLightTertiary, LightColorScheme.tertiary)
        assertEquals("Dark tertiary must be warm bronze/amber token", CharcoalDarkTertiary, DarkColorScheme.tertiary)
    }

    @Test
    fun typography_hasAppropriateScaleHierarchy() {
        assertTrue("titleLarge size must be greater than bodyLarge", Typography.titleLarge.fontSize.value > Typography.bodyLarge.fontSize.value)
        assertTrue("bodyLarge size must be greater than labelSmall", Typography.bodyLarge.fontSize.value > Typography.labelSmall.fontSize.value)
        assertEquals("titleLarge must use semi-bold font weight", FontWeight.SemiBold, Typography.titleLarge.fontWeight)
        assertEquals("labelSmall must be 11sp for compact timestamp rendering", 11.sp, Typography.labelSmall.fontSize)
    }

    @Test
    fun userPreferences_dynamicColorEnabledByDefault() {
        val prefs = UserPreferences()
        assertTrue("Material You dynamic colors must be enabled by default", prefs.dynamicColor)
    }

    @Test
    fun userPreferences_dynamicColorConfigurable() {
        val prefs = UserPreferences(dynamicColor = false)
        assertFalse("Dynamic color should be toggleable", prefs.dynamicColor)
    }
}
