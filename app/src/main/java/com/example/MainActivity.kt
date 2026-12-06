package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.navigation.LuminaApp
import com.example.widget.WidgetKeys

class MainActivity : ComponentActivity() {

    private var deepLinkWallpaperId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkWallpaperId = intent?.getStringExtra(WidgetKeys.EXTRA_WALLPAPER_ID)

        setContent {
            LuminaApp(
                deepLinkWallpaperId = deepLinkWallpaperId,
                onDeepLinkConsumed = { deepLinkWallpaperId = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val wallpaperId = intent.getStringExtra(WidgetKeys.EXTRA_WALLPAPER_ID)
        if (!wallpaperId.isNullOrBlank()) {
            deepLinkWallpaperId = wallpaperId
        }
    }
}
