package com.pdcraft.zenezing

import android.content.pm.ActivityInfo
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.lifecycle.lifecycleScope
import com.pdcraft.zenezing.domain.statefile.StateFileCodec
import com.pdcraft.zenezing.services.assets.api.AssetRead
import com.pdcraft.zenezing.services.state.api.ShownPiano
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.isDemoLayout
import com.pdcraft.zenezing.services.state.api.shownPiano
import com.pdcraft.zenezing.ui.app.App
import com.pdcraft.zenezing.ui.app.collectForViews
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.settings.AppInfo
import com.pdcraft.zenezing.ui.settings.StateFileActions
import com.pdcraft.zenezing.ui.theme.WindowLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var holder: EngineHolder

    // Takes back what still waits for the start-up loads.
    private var stopWaiting: () -> Unit = {}

    private lateinit var demo: DemoControl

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
        demo = createDemo(isRecreated = savedInstanceState != null)
        val uiLog = createUiLog()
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
                // Before the first frame, so a restored Piano starts in landscape.
                requestedOrientation = screenOrientationOf(holder.store.state.value)
                setContent {
                    // An instrument must not click on every tap; this silences the system click of Compose clickables app-wide.
                    SoundEffectOnInteraction(enabled = false) {
                        val state by holder.store.state.collectForViews()
                        ProvideLanguage(state.settings.language) {
                            App(
                                state = state,
                                dispatch = holder.store::dispatch,
                                notes = holder.notes,
                                appInfo = appInfo,
                                loader = holder.loader,
                                uiLog = uiLog,
                                traceScreen = holder::traceScreen,
                                traceFlash = holder.traceFlash,
                                backHandler = { enabled, onBack -> BackHandler(enabled, onBack) },
                                hits = holder.store.hits,
                                windowLook = windowLook,
                                cpuLoad = holder.cpuSampler?.readouts,
                                stateFile = stateFile,
                                stageImages = holder.stageImages,
                                onDemoPads = demo::setPads,
                                onDemoButtonDown = demo::onButtonDown,
                            )
                        }
                        FollowDemo(demoPhase(state))
                        FollowOrientation(screenOrientationOf(state))
                    }
                }
            }
    }

    @Composable
    private fun FollowDemo(phase: DemoPhase) {
        LaunchedEffect(phase) { demo.follow(phase) }
    }

    @Composable
    private fun FollowOrientation(orientation: Int) {
        DisposableEffect(orientation) {
            requestedOrientation = orientation
            onDispose {}
        }
    }

    // sensorLandscape: landscape either way up, the sensor decides, also with rotation locked; unspecified gives the rotation back.
    private fun screenOrientationOf(state: State): Int =
        if (shownPiano(state) is ShownPiano.Keys) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

    // Dispatchers.Main, not the scope's immediate one: a state's reader must not run inside the dispatch that made it.
    @Suppress("InjectDispatcher") // The shell is where dispatchers are created.
    private fun createDemo(isRecreated: Boolean): DemoControl {
        val named = if (BuildConfig.DEBUG) namedTake(this) else null
        val control =
            DemoControl(window, holder.store.state, holder.store::dispatch, holder.loader, takeName = named?.name ?: DEMO_TAKE_ASSET) {
                named?.let { AssetRead.Bytes(it.readBytes()) } ?: holder.assetSource.read(DEMO_TAKE_ASSET)
            }
        // Not again on an Activity re-created with the same intent.
        if (named != null && !isRecreated) {
            lifecycleScope.launch(Dispatchers.Main) {
                control.startWhenReady()
                logSlides(holder.store.state)
            }
        }
        return control
    }

    private fun createUiLog(): UiLog? {
        // Debug builds only, asked by the `demo_record` start extra; else null.
        val recorderUiLine = startDemoRecorder(this, holder.loader) { isDemoLayout(holder.store.state.value) }
        if (!BuildConfig.DIAGNOSTICS) return null
        return UiLog {
            Log.i(EngineHolder.TAG, it)
            recorderUiLine?.invoke(it)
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
        val configuration = resources.configuration.inLanguage(holder.store.state.value.settings.language)
        Toast.makeText(applicationContext, createConfigurationContext(configuration).getText(text), Toast.LENGTH_SHORT).show()
    }

    override fun onStart() {
        super.onStart()
        holder.start()
        holder.cpuSampler?.started(true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        demo.setInFront(hasFocus)
        if (hasFocus) holder.focusGained() else holder.endGesture()
    }

    override fun onResume() {
        super.onResume()
        // Back without a focus change, which would tell it: the pause took it out of front.
        demo.setInFront(hasWindowFocus())
    }

    override fun onPause() {
        demo.setInFront(false)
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
