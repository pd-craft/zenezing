package com.dpcraft.zenezing.ui.settings

/** The Settings rows Export state and Import state (debug and measure builds): the Shell opens the system file pickers. */
data class StateFileActions(val onExport: () -> Unit, val onImport: () -> Unit)
