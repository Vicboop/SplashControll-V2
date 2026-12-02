package com.splashcontroll.v2

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.splashcontroll.v2.data.AppPreferencesStore
import com.splashcontroll.v2.data.WorkoutPlanStore
import com.splashcontroll.v2.navigation.NavGraphV2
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
                NavGraphV2()
            }
        }
    }
}
