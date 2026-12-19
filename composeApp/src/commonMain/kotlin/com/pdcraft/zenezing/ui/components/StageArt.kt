package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector

// The Christmas Stage's vector art: the firs, the twinkling star, the banner's ribbon ends and the sleigh with Santa and two
// reindeer. The path data is copied from the approved SVG designs. Each art takes its colours from the Stage look, so it carries
// none; the Stage draws each into its cache once per size or celebration (FestiveDraw, StageBackdrop), never per frame.

// The fir: a 40 × 60 viewport, its tip at the top and its trunk on the ledge at the bottom.
private const val FIR_VIEWPORT_WIDTH = 40f
private const val FIR_VIEWPORT_HEIGHT = 60f

/** A tiered fir: its boughs and trunk in [bodyColor], the snow on its tip and tier edges in [snowColor]. */
internal fun firArt(bodyColor: Color, snowColor: Color): ImageVector =
    vectorArt("fir", FIR_VIEWPORT_WIDTH, FIR_VIEWPORT_HEIGHT) {
        val body = SolidColor(bodyColor)
        val snow = SolidColor(snowColor)
        filled("M 17.6 52 L 22.4 52 L 22.4 60 L 17.6 60 Z", body)
        filled(
            "M 20 0 Q 23.2 9.4 31 17.2 Q 27 17.4 23.2 13.8 Q 27.6 24.4 35.4 32.4 Q 30.4 32.4 24.6 28.2 Q 30 " +
                "40.6 39.4 50.4 Q 31 53.4 20 53 Q 9 53.4 0.6 50.4 Q 10 40.6 15.4 28.2 Q 9.6 32.4 4.6 32.4 Q 12.4 " +
                "24.4 16.8 13.8 Q 13 17.4 9 17.2 Q 16.8 9.4 20 0 Z",
            body,
        )
        filled("M 20 0 Q 22 5.6 24.8 9.4 Q 22.4 11 20 9.6 Q 17.6 11 15.2 9.4 Q 18 5.6 20 0 Z", snow)
        filled("M 31 17.2 Q 27.6 17.3 24.6 15 L 24.9 12.7 Q 28.2 15 31 17.2 Z", snow)
        filled("M 9 17.2 Q 12.4 17.3 15.4 15 L 15.1 12.7 Q 11.8 15 9 17.2 Z", snow)
        filled("M 35.4 32.4 Q 31 32.4 26.2 29.6 L 26.6 27.2 Q 31.2 30 35.4 32.4 Z", snow)
        filled("M 4.6 32.4 Q 9 32.4 13.8 29.6 L 13.4 27.2 Q 8.8 30 4.6 32.4 Z", snow)
    }

// The twinkle: a four-point star on a 24-unit square.
private const val TWINKLE_VIEWPORT = 24f

/** A four-point twinkle in [color]. */
internal fun twinkleArt(color: Color): ImageVector =
    vectorArt("twinkle", TWINKLE_VIEWPORT) {
        val paint = SolidColor(color)
        filled("M 12 0 Q 13 10 16.6 12 Q 13 14 12 24 Q 11 14 7.4 12 Q 11 10 12 0 Z", paint)
        filled(
            "M 4.6 12 Q 10.4 10.9 12 12 Q 10.4 13.1 4.6 12 Z M 19.4 12 Q 13.6 13.1 12 12 Q 13.6 10.9 19.4 12 " +
                "Z",
            paint,
        )
    }

// The ribbon's end: a 22 × 34 cap whose band is 26 units tall from the top at 1, its tail hanging behind the band. The middle
// between the two ends is the look's band colour stretched to the text, so the caps keep their size.
internal const val BANNER_BAND_UNITS = 26f
internal const val BANNER_BAND_TOP = 1f
internal const val BANNER_CAP_WIDTH = 22f
internal const val BANNER_CAP_HEIGHT = 34f
// The shades over the ribbon, the art's own opacities.
private const val BANNER_TAIL_SHADE = 0.28f
private const val BANNER_FOLD_SHADE = 0.55f
private const val BANNER_FOLD_LINE_ALPHA = 0.18f
private const val BANNER_FOLD_LINE_WIDTH = 0.6f
private const val BANNER_TAIL = "M 0 7 L 17 7 L 17 33 L 0 33 L 5.6 20 Z"

/** One end of the banner's ribbon: its band in [ribbonColor] and its shades in [shadeColor]; the other end is this mirrored. */
internal fun bannerCapArt(ribbonColor: Color, shadeColor: Color): ImageVector =
    vectorArt("banner-cap", BANNER_CAP_WIDTH, BANNER_CAP_HEIGHT) {
        val ribbon = SolidColor(ribbonColor)
        val shade = SolidColor(shadeColor)
        filled(BANNER_TAIL, ribbon)
        filled(BANNER_TAIL, shade, alpha = BANNER_TAIL_SHADE)
        filled("M 12 27 L 17 33 L 17 27 Z", shade, alpha = BANNER_FOLD_SHADE)
        filled("M 12 1 L 22 1 L 22 27 L 12 27 Z", ribbon)
        stroked("M 12.4 1.4 L 12.4 26.6", BANNER_FOLD_LINE_WIDTH, StrokeCap.Butt, shade, alpha = BANNER_FOLD_LINE_ALPHA)
    }

// The sleigh's viewport: the art's own units, one colour (the look's sleigh colour).
private const val SLEIGH_VIEWPORT_WIDTH = 147.5f
private const val SLEIGH_VIEWPORT_HEIGHT = 45.7f

/** The sleigh with Santa and two reindeer, facing right, in [color]. */
@Suppress("MagicNumber", "LongMethod") // The approved art: its paths, and its line weights in its units.
internal fun sleighArt(color: Color): ImageVector =
    vectorArt("sleigh", SLEIGH_VIEWPORT_WIDTH, SLEIGH_VIEWPORT_HEIGHT) {
        val paint = SolidColor(color)
        stroked("M 50.31 25.19 L 96.01 28.86", 1.4f, StrokeCap.Round, paint)
        stroked("M 96.01 28.86 L 113.25 26.44", 1.4f, StrokeCap.Round, paint)
        stroked("M 32.47 21.57 Q 64.73 28.57 96.99 22", 0.9f, StrokeCap.Round, paint)
        filled(
            "M 5.13 38.52 L 4.15 17.94 C 3.86 13.63 8.17 11.86 10.52 14.22 C 12.09 15.78 10.91 18.53 8.76 " +
                "17.94 L 9.34 27.74 L 34.04 27.74 C 39.92 27.74 43.84 23.33 48.25 20.88 C 52.17 18.72 56.58 20.1 " +
                "56.19 23.62 C 55.89 26.37 52.27 27.15 51.29 24.8 C 47.27 29.21 45.8 38.52 38.94 38.52 Z",
            paint,
        )
        stroked(
            "M 1.7 44.01 L 46.78 44.01 C 53.64 44.01 58.15 40.48 57.17 36.17 C 56.48 33.23 53.05 33.23 53.05 " +
                "35.78",
            2.2f,
            StrokeCap.Round,
            paint,
        )
        stroked("M 11.5 37.54 L 11.5 44.01", 1.98f, StrokeCap.Butt, paint)
        stroked("M 35.02 37.54 L 35.02 44.01", 1.98f, StrokeCap.Butt, paint)
        filled(
            "M 9.15 27.74 C 8.17 21.86 9.54 18.14 12.48 17.35 L 11.5 15.39 L 15.03 16.18 L 14.24 17.74 C " +
                "16.79 19.12 16.79 23.82 15.62 27.74 Z",
            paint,
        )
        filled("M 14.44 28.23 C 13.46 19.9 16.4 14.61 21.89 14.22 C 27.18 14.02 30.12 18.92 29.73 28.23 Z", paint)
        filled("M 21.89 11.67 C 22.28 16.57 26 17.94 28.75 14.22 L 27.18 11.28 Z", paint)
        filled("M 19.93 9.9 C 20.12 5.2 24.83 3.83 26.98 8.34 Z", paint)
        filled("M 20.52 6.96 C 18.85 3.73 15.91 2.46 13.26 3.44 L 14.24 5 C 16.6 4.61 18.56 6.18 20.12 9.32 Z", paint)
        filled("M 20.03 10.88 A 3.43 3.43 0 1 0 26.89 10.88 A 3.43 3.43 0 1 0 20.03 10.88 Z", paint)
        filled("M 11.6 4.22 A 1.76 1.76 0 1 0 15.12 4.22 A 1.76 1.76 0 1 0 11.6 4.22 Z", paint)
        stroked("M 25.22 19.41 L 32.08 21.47", 2.55f, StrokeCap.Round, paint)
        filled("M 30.9 21.57 A 1.57 1.57 0 1 0 34.04 21.57 A 1.57 1.57 0 1 0 30.9 21.57 Z", paint)
        filled("M 70.34 27.49 L 66.42 24.84 L 68.67 29.74 Z", paint)
        filled(
            "M 69.16 29.84 C 69.16 25.43 74.06 23.96 81.9 23.96 C 88.76 23.96 93.66 24.35 95.82 27.29 C 97.19 " +
                "30.43 94.64 34.15 88.76 35.13 C 82.88 36.11 75.04 35.72 72.1 34.74 C 70.14 33.96 69.16 31.8 " +
                "69.16 29.84 Z",
            paint,
        )
        filled(
            "M 89.25 26.41 C 91.7 22.49 93.66 19.26 95.62 16.51 L 100.13 18.67 C 98.56 21.61 97.19 24.94 " +
                "96.21 29.25 Z",
            paint,
        )
        filled(
            "M 95.03 16.9 C 96.01 14.55 99.15 14.06 101.11 15.24 L 106.01 17.88 C 107.38 18.67 107.09 20.53 " +
                "105.42 20.63 L 100.91 20.73 C 97.97 20.73 95.52 19.65 95.03 16.9 Z",
            paint,
        )
        filled("M 96.6 15.92 L 92.88 14.36 L 96.01 17.98 Z", paint)
        stroked("M 92.68 32.78 L 97.19 37.29 L 102.28 36.31", 2.3f, StrokeCap.Round, paint)
        stroked("M 74.26 33.76 L 69.75 38.27 L 64.26 39.25", 2.3f, StrokeCap.Round, paint)
        stroked("M 90.52 33.76 L 93.66 39.25 L 98.17 40.62", 2.3f, StrokeCap.Round, paint)
        stroked("M 76.61 34.74 L 73.08 40.23 L 68.18 42.19", 2.3f, StrokeCap.Round, paint)
        stroked("M 97.38 15.53 L 95.62 11.42 L 92.68 8.08 L 89.35 6.71", 1.5f, StrokeCap.Round, paint)
        stroked("M 95.62 11.42 L 98.76 8.08", 1.5f, StrokeCap.Round, paint)
        stroked("M 93.56 9.06 L 93.46 4.75", 1.5f, StrokeCap.Round, paint)
        stroked("M 99.15 15.14 L 100.13 11.22 L 102.87 8.28", 1.5f, StrokeCap.Round, paint)
        stroked("M 100.13 11.22 L 103.26 11.81", 1.5f, StrokeCap.Round, paint)
        filled("M 109.84 24.09 L 105.92 21.44 L 108.17 26.34 Z", paint)
        filled(
            "M 108.66 26.44 C 108.66 22.03 113.56 20.56 121.4 20.56 C 128.26 20.56 133.16 20.95 135.32 23.89 " +
                "C 136.69 27.03 134.14 30.75 128.26 31.73 C 122.38 32.71 114.54 32.32 111.6 31.34 C 109.64 30.56 " +
                "108.66 28.4 108.66 26.44 Z",
            paint,
        )
        filled(
            "M 128.75 23.01 C 131.2 19.09 133.16 15.86 135.12 13.11 L 139.63 15.27 C 138.06 18.21 136.69 " +
                "21.54 135.71 25.85 Z",
            paint,
        )
        filled(
            "M 134.53 13.5 C 135.51 11.15 138.65 10.66 140.61 11.84 L 145.51 14.48 C 146.88 15.27 146.59 " +
                "17.13 144.92 17.23 L 140.41 17.33 C 137.47 17.33 135.02 16.25 134.53 13.5 Z",
            paint,
        )
        filled("M 136.1 12.52 L 132.38 10.96 L 135.51 14.58 Z", paint)
        stroked("M 132.18 29.38 L 136.69 33.89 L 141.78 32.91", 2.3f, StrokeCap.Round, paint)
        stroked("M 113.76 30.36 L 109.25 34.87 L 103.76 35.85", 2.3f, StrokeCap.Round, paint)
        stroked("M 130.02 30.36 L 133.16 35.85 L 137.67 37.22", 2.3f, StrokeCap.Round, paint)
        stroked("M 116.11 31.34 L 112.58 36.83 L 107.68 38.79", 2.3f, StrokeCap.Round, paint)
        stroked("M 136.88 12.13 L 135.12 8.02 L 132.18 4.68 L 128.85 3.31", 1.5f, StrokeCap.Round, paint)
        stroked("M 135.12 8.02 L 138.26 4.68", 1.5f, StrokeCap.Round, paint)
        stroked("M 133.06 5.66 L 132.96 1.35", 1.5f, StrokeCap.Round, paint)
        stroked("M 138.65 11.74 L 139.63 7.82 L 142.37 4.88", 1.5f, StrokeCap.Round, paint)
        stroked("M 139.63 7.82 L 142.76 8.41", 1.5f, StrokeCap.Round, paint)
    }
