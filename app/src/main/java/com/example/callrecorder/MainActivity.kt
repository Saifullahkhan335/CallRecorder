package com.example.callrecorder

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.callrecorder.recorder.CallRecorderService
import com.example.callrecorder.recorder.RecorderNotifications
import com.example.callrecorder.util.Permissions
import com.example.callrecorder.ui.home.HomeScreen
import com.example.callrecorder.ui.onboarding.OnboardingScreen
import com.example.callrecorder.ui.settings.SettingsScreen
import com.example.callrecorder.ui.theme.CallRecorderTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ArmRecorderWhileVisible()
            CallRecorderTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }
}

/**
 * Arms the recorder whenever the app is on screen with auto-record on: a foreground service
 * started now keeps mic access after the app goes to the background.
 */
@Composable
private fun ArmRecorderWhileVisible() {
    val context = LocalContext.current
    val prefs = context.app.prefs
    val autoRecord by prefs.autoRecord.collectAsStateWithLifecycle()
    val onboardingDone by prefs.onboardingDone.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(autoRecord, onboardingDone) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (autoRecord && onboardingDone && Permissions.hasMic(context)) {
                RecorderNotifications.cancelRearm(context)
                runCatching { CallRecorderService.arm(context) }
                    .onFailure { Log.w("MainActivity", "Could not arm recorder: ${it.message}") }
            } else if (!autoRecord) {
                CallRecorderService.disarm(context)
            } else {
                // Onboarding or mic permission still pending; armed on a later resume.
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val prefs = LocalContext.current.app.prefs
    val onboardingDone by prefs.onboardingDone.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }

    when {
        !onboardingDone -> OnboardingScreen(onDone = {
            prefs.setOnboardingDone(true)
            showSettings = false
        })
        showSettings -> {
            BackHandler { showSettings = false }
            SettingsScreen(onBack = { showSettings = false })
        }
        else -> HomeScreen(onOpenSettings = { showSettings = true })
    }
}
