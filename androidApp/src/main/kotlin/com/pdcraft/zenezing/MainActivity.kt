package com.pdcraft.zenezing

import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.SoundEffectOnInteraction
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.ui.app.App
import com.pdcraft.zenezing.ui.app.collectForViews
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.settings.AppInfo
import com.pdcraft.zenezing.ui.settings.StateFileActions
import com.pdcraft.zenezing.ui.theme.WindowLook

class MainActivity : ComponentActivity() {
    private lateinit var holder: EngineHolder

    // Takes back what still waits for the start-up loads.
    private var stopWaiting: () -> Unit = {}

    // Settings' Export state and Import state (debug and measure builds): the system pickers here, the file IO in the holder.
    private val exportState =
        registerForActivityResult(ActivityResultContracts.CreateDocument(STATE_FILE_MIME)) { uri ->
            if (uri != null) {
                holder.exportState(contentResolver, uri) { written ->
                    showResult(if (written) R.string.state_export_done else R.string.state_export_failed)
                }
            }
        }
    private val importState =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                holder.importState(contentResolver, uri) { applied ->
                    showResult(if (applied) R.string.state_import_done else R.string.state_import_refused)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The volume keys move the media volume, also while nothing sounds.
        volumeControlStream = AudioManager.STREAM_MUSIC
        holder = EngineHolder.obtain(intent, applicationContext.assets, applicationContext.filesDir)
        holder.traceDisplay(this)
        val uiLog = if (BuildConfig.DIAGNOSTICS) UiLog { Log.i(EngineHolder.TAG, it) } else null
        val appInfo =
            AppInfo(
                appName = getString(R.string.app_name),
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE,
            )
        // The theme root hands over its bars' look on its first composition and on each theme change.
        val windowLook = WindowLook { isDark, page -> applyWindowLook(isDark, page) }
        val stateFile =
            if (BuildConfig.DIAGNOSTICS) {
                StateFileActions(
                    onExport = { exportState.launch(StateFileCodec.FILE_NAME) },
                    // Any type: a state file pushed or downloaded may not be typed as JSON; the codec refuses what it cannot read.
                    onImport = { importState.launch(arrayOf(ANY_FILE_MIME)) },
                )
            } else {
                null
            }
        // Wait for SettingsLoaded + PresetsLoaded before setContent so the first frame follows saved theme and preset.
        stopWaiting =
            holder.whenInitialStateLoaded {
                if (isDestroyed || isFinishing) return@whenInitialStateLoaded
                setContent {
                    // An instrument must not click on every tap; this silences the system click of Compose clickables app-wide.
                    SoundEffectOnInteraction(enabled = false) {
                        val state by holder.store.state.collectForViews()
                        App(
                            state = state,
                            dispatch = holder.store::dispatch,
                            notes = holder.notes,
                            appInfo = appInfo,
                            uiLog = uiLog,
                            traceScreen = holder::traceScreen,
                            traceFlash = holder.traceFlash,
                            backHandler = { enabled, onBack -> BackHandler(enabled, onBack) },
                            hits = holder.store.hits,
                            windowLook = windowLook,
                            cpuLoad = holder.cpuSampler?.readouts,
                            stateFile = stateFile,
                            stageImages = holder.stageImages,
                        )
                    }
                }
            }
    }

    private fun applyWindowLook(isDark: Boolean, pageColor: Color) {
        val transparentBar = pageColor.copy(alpha = 0f).toArgb()
        val barStyle =
            if (isDark) {
                SystemBarStyle.dark(transparentBar)
            } else {
                SystemBarStyle.light(transparentBar, transparentBar)
            }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        window.decorView.setBackgroundColor(pageColor.toArgb())
    }

    private fun showResult(@StringRes text: Int) {
        Toast.makeText(applicationContext, text, Toast.LENGTH_SHORT).show()
    }

    override fun onStart() {
        super.onStart()
        holder.start()
        holder.cpuSampler?.started(true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) holder.renewCoresLater() else holder.endGesture()
    }

    override fun onPause() {
        holder.flushPersistenceSync()
        super.onPause()
    }

    override fun onStop() {
        holder.cpuSampler?.started(false)
        holder.flushPersistenceSync()
        holder.stop(changingConfigurations = isChangingConfigurations)
        super.onStop()
    }

    override fun onDestroy() {
        stopWaiting()
        // A configuration change keeps the holder for the next Activity; the last finish ends it.
        holder.release(finishing = isFinishing)
        super.onDestroy()
    }

    private companion object {
        const val STATE_FILE_MIME = "application/json"
        const val ANY_FILE_MIME = "*/*"
    }
}
