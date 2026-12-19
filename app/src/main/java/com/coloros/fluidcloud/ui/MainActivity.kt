package com.coloros.fluidcloud.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.coloros.fluidcloud.ui.screens.SettingsScreen
import com.coloros.fluidcloud.ui.theme.FluidCloudTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FluidCloudTheme {
                SettingsScreen()
            }
        }
    }
}
