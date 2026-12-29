package com.pdcraft.zenezing.ui.instrument

// The header's three segments, gear and caption fit from about this width (estimate: verified on the screenshots).
// Pixel 7 portrait (411 dp) ellipsized the view segments with the caption shown (phone, 2026-12-18).
internal const val PAD_LAYOUT_CAPTION_MIN_WIDTH_DP = 480f

/** Whether the pad layout button shows its caption: from [PAD_LAYOUT_CAPTION_MIN_WIDTH_DP] of header width, else its glyph only. */
internal fun padLayoutCaptionShown(headerWidthDp: Float): Boolean = headerWidthDp >= PAD_LAYOUT_CAPTION_MIN_WIDTH_DP
