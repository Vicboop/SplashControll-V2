package com.splashcontroll.v2

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.splashcontroll.v2.data.AppPreferencesStore
import com.splashcontroll.v2.data.WorkoutPlanStore
import com.splashcontroll.v2.navigation.NavGraphV2
import com.splashcontroll.v2.ui.theme.SplashTheme
import com.splashcontroll.v2.ui.theme.SplashV2Theme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseInitializer.initialize(this)
        AppPreferencesStore.init(this)
        WorkoutPlanStore.init(this)
        enableEdgeToEdge()
        setContent {
            val prefs by AppPreferencesStore.prefs.collectAsState()
            SplashV2Theme(mode = prefs.themeMode) {
                val colors = SplashTheme.colors
                val view = LocalView.current
                LaunchedEffect(colors.background, colors.isDark) {
                    window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !colors.isDark
                    controller.isAppearanceLightNavigationBars = !colors.isDark
                }
                NavGraphV2()
            }
        }
    }
}
