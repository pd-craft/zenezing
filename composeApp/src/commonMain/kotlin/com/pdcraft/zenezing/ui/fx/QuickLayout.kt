package com.pdcraft.zenezing.ui.fx

/** Where Quick's tabs stand to its open card, and the card's own columns: a short, wide view area has room beside the tabs, not below. */
internal enum class QuickLayout(val cardColumns: CardColumns) {
    TabsAbove(CardColumns.One),
    TabsBeside(CardColumns.Two),
}
