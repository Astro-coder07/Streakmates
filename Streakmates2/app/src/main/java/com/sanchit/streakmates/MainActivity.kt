package com.sanchit.streakmates

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.sanchit.streakmates.data.Phase
import com.sanchit.streakmates.data.Repo
import com.sanchit.streakmates.ui.AuthScreen
import com.sanchit.streakmates.ui.HomeScreen
import com.sanchit.streakmates.ui.SmBackground
import com.sanchit.streakmates.ui.SmTheme
import com.sanchit.streakmates.ui.SplashScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        Repo.init(this)
        setContent {
            SmTheme {
                SmBackground {
                    Surface(
                        color = Color.Transparent,
                        contentColor = Color.White,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        var showSplash by remember { mutableStateOf(true) }
                        val phase by Repo.phase.collectAsState()

                        if (showSplash) {
                            SplashScreen(onFinished = { showSplash = false })
                        } else {
                            when (phase) {
                                Phase.LOADING -> Box(
                                    Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = Color.White)
                                }
                                Phase.OUT -> AuthScreen()
                                Phase.IN -> HomeScreen()
                            }
                        }
                    }
                }
            }
        }
    }
}