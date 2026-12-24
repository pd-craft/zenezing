package com.pdcraft.zenezing

import android.view.KeyboardShortcutGroup
import android.view.Menu
import android.view.MotionEvent
import android.view.Window

/** A window's callback put around [app], the one the window had: a subclass sees the system's events before or after [app] does. */
internal open class WindowCallbackWrapper(val app: Window.Callback) : Window.Callback by app {
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = app.dispatchTouchEvent(event)

    // Kotlin's delegation leaves out an interface's default methods.
    override fun onProvideKeyboardShortcuts(data: List<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) =
        app.onProvideKeyboardShortcuts(data, menu, deviceId)

    override fun onPointerCaptureChanged(hasCapture: Boolean) = app.onPointerCaptureChanged(hasCapture)
}
