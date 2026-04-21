package com.ytmusic.downloader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.ytmusic.downloader.ui.theme.theme.YTMusicDownloaderTheme
import com.ytmusic.downloader.ui.MainScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            YTMusicDownloaderTheme {
                MainScreen()
            }
        }
    }
}