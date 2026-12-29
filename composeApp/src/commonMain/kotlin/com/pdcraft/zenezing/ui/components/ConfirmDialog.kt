package com.pdcraft.zenezing.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A confirm before a destructive change: title and text in their roles, a Primary confirm and a Secondary cancel. */
@Suppress("LongParameterList") // The texts, two callbacks and two modifiers are the dialog's whole contract.
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmModifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { AppText(title, TextRole.Heading) },
        text = { AppText(text, TextRole.Body) },
        confirmButton = { PageActionButton(confirmText, onConfirm, confirmModifier, ButtonStyle.Primary) },
        dismissButton = { PageActionButton(cancelText, onDismiss, style = ButtonStyle.Secondary) },
    )
}
