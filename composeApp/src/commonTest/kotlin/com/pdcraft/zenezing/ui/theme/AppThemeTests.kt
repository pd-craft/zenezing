package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.ui.components.FrostSliderSkin
import com.pdcraft.zenezing.ui.components.PlainSliderSkin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("FunctionName")
class AppThemeTests {
    @Test
    fun SizeClasses_ScaleMonotonicallyWithFixedTokensShared() {
        val compact = themeValuesFor(WindowSizeClassBucket.Compact)
        val medium = themeValuesFor(WindowSizeClassBucket.Medium)
        val expanded = themeValuesFor(WindowSizeClassBucket.Expanded)

        assertTrue(compact.type.body < medium.type.body)
        assertTrue(medium.type.body < expanded.type.body)
        assertEquals(12.sp, compact.type.caption)
        assertEquals(12.sp, expanded.type.caption)

        assertTrue(compact.spacing.medium < medium.spacing.medium)
        assertTrue(medium.spacing.medium < expanded.spacing.medium)

        assertTrue(compact.pad.gap < medium.pad.gap)
        assertTrue(medium.pad.gap < expanded.pad.gap)
        assertTrue(compact.pad.minPadSide < compact.pad.maxPadSide)
        assertTrue(medium.pad.minPadSide < medium.pad.maxPadSide)
        assertTrue(expanded.pad.minPadSide < expanded.pad.maxPadSide)

        for (theme in listOf(compact, medium, expanded)) {
            assertEquals(48.dp, theme.sizes.touchTarget)
            assertEquals(24.dp, theme.sizes.glyph)
            assertEquals(8.dp, theme.sizes.targetGap)
            assertEquals(48.dp, theme.sizes.controlRow)
            assertEquals(64.dp, theme.sizes.controlRowWithCaption)
            assertEquals(16.dp, theme.sizes.sideMargin)
            assertEquals(200.dp, theme.sizes.minFxPanelHeight)
        }
    }

    // Owner 2026-12-18: only Christmas lights a slider's value line, brighter than the C pad's glory; the Studio themes keep a plain line.
    @Test
    fun SliderGlow_ChristmasOnly_BrighterAndWiderThanThePadGlory() {
        for (bucket in WindowSizeClassBucket.entries) {
            for (mode in ThemeMode.entries) {
                val theme = themeValuesFor(bucket, mode)
                val glow = theme.controls.sliderGlow
                if (mode != ThemeMode.Christmas) {
                    assertNull(glow, "$mode $bucket")
                    continue
                }
                assertNotNull(glow, "$mode $bucket")
                assertTrue(glow.glowAlpha > theme.pad.rootGlowAlpha, "$mode $bucket peak")
                assertTrue(glow.glowAlpha <= 1f, "$mode $bucket peak")
                assertTrue(glow.reach > theme.pad.rootGlowReach, "$mode $bucket reach")
                assertTrue(glow.coreReach < glow.reach, "$mode $bucket core")
            }
        }
    }

    @Test
    fun SliderSkin_ChristmasFrostBarStudioPlain() {
        assertIs<FrostSliderSkin>(themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas).controls.sliderSkin)
        for (studio in listOf(ThemeMode.Dark, ThemeMode.Light)) {
            assertSame(PlainSliderSkin, themeValuesFor(WindowSizeClassBucket.Compact, studio).controls.sliderSkin, "$studio")
        }
    }

    @Test
    fun BuiltInPresets_ExposeDarkAndLightModes() {
        val dark = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Dark)
        val light = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Light)

        assertTrue(dark.isDark)
        assertFalse(light.isDark)
        assertEquals(themePresetFor(ThemeMode.Dark).colors.background, dark.colors.background)
        assertEquals(themePresetFor(ThemeMode.Light).colors.background, light.colors.background)
    }

    @Test
    fun Christmas_FillsTheFestiveSlotsOnTheDarkBase_StudioThemesLeaveThemEmpty() {
        val christmas = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas)

        assertTrue(christmas.isDark)
        // Its own palette on the navy, with the Studio Dark pad roles and scrim (the pads keep their look).
        val studioDark = themePresetFor(ThemeMode.Dark).colors
        assertEquals(ChristmasPalette.navy, christmas.colors.background)
        assertEquals(studioDark.padFace, christmas.colors.padFace)
        assertEquals(studioDark.padFlash, christmas.colors.padFlash)
        assertEquals(studioDark.scrim, christmas.colors.scrim)
        assertNotNull(christmas.stage)
        assertNotNull(christmas.padSkin)
        assertNotNull(christmas.hitEffect)
        assertNotNull(christmas.pad.flashGlow)
        // Christmas's ring is its own pad style: thinner than the Studio one.
        assertTrue(christmas.pad.flashWidth < themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Dark).pad.flashWidth)
        val christmasPreset = themePresetFor(ThemeMode.Christmas)
        assertNotNull(christmasPreset.knit)
        assertNotNull(christmasPreset.icicles)
        assertNotNull(christmasPreset.garland)
        for (studio in listOf(ThemeMode.Dark, ThemeMode.Light)) {
            val theme = themeValuesFor(WindowSizeClassBucket.Compact, studio)
            assertNull(theme.stage, "$studio")
            assertNull(theme.padSkin, "$studio")
            assertNull(theme.hitEffect, "$studio")
            assertNull(theme.pad.flashGlow, "$studio")
            val preset = themePresetFor(studio)
            assertNull(preset.knit, "$studio")
            assertNull(preset.icicles, "$studio")
            assertNull(preset.garland, "$studio")
        }
    }

    @Test
    fun CustomPreset_PreservesOwnTypographyPaddingAndRadiiAcrossSizeClasses() {
        val preset =
            ThemePreset(
                isDark = true,
                colors = themePresetFor(ThemeMode.Dark).colors,
                controls = themePresetFor(ThemeMode.Dark).controls,
                type = AppTypeScale(12.sp, 13.sp, 15.sp, 19.sp, 26.sp, fontFamily = FontFamily.Monospace),
                spacing = AppSpacing(labelGap = 2.dp, small = 6.dp, medium = 12.dp, large = 18.dp, rowPadding = 3.dp),
                radii = AppRadii(control = 4.dp, pill = 8.dp),
                padStyle =
                    AppPadStyle(
                        cornerRadius = 6.dp, rimWidth = 1.dp, rootRimWidth = 2.dp, flashWidth = 3.dp, flashSpread = 0.25f,
                        gestureLineWidth = 1.dp, gestureCrosshairAlpha = 0.5f, gestureTrailWidth = 3.dp,
                        trailDotRadius = 1.dp, trailReach = 16.dp, trailSpacing = 6.dp,
                        rootGlowReach = 8.dp, rootGlowAlpha = 0.5f, rootGlowGapShare = 0.5f, labelBelowCentre = 0.2f,
                    ),
            )
        val compact = resolveTheme(preset, WindowSizeClassBucket.Compact)
        val medium = resolveTheme(preset, WindowSizeClassBucket.Medium)
        val expanded = resolveTheme(preset, WindowSizeClassBucket.Expanded)

        assertEquals(FontFamily.Monospace, compact.type.fontFamily)
        assertEquals(FontFamily.Monospace, expanded.type.fontFamily)
        assertEquals(13.sp, compact.type.body)
        assertEquals(14.sp, medium.type.body)
        assertEquals(15.sp, expanded.type.body)
        assertEquals(12.sp, expanded.type.caption)

        assertEquals(12.dp, compact.spacing.medium)
        assertEquals(16.dp, medium.spacing.medium)
        assertEquals(20.dp, expanded.spacing.medium)
        assertEquals(3.dp, compact.spacing.rowPadding)
        assertEquals(5.dp, medium.spacing.rowPadding)
        // Text roles follow the preset's scale and colours.
        assertEquals(12.sp, expanded.text.hint.fontSize)
        assertEquals(preset.colors.muted, expanded.text.hint.color)
        assertEquals(16.sp, medium.text.value.fontSize)
        assertEquals(preset.colors.sliderValue, medium.text.value.color)
        assertEquals(FontFamily.Monospace, compact.text.label.fontFamily)

        assertEquals(4.dp, compact.radii.control)
        assertEquals(8.dp, expanded.radii.pill)
        assertEquals(6.dp, compact.pad.cornerRadius)
        assertEquals(8.dp, medium.pad.cornerRadius)
        assertEquals(10.dp, expanded.pad.cornerRadius)
        assertEquals(3.dp, expanded.pad.gestureTrailWidth)
        assertEquals(0.2f, compact.pad.labelBelowCentre)
        assertEquals(48.dp, expanded.sizes.touchTarget)
    }

}
