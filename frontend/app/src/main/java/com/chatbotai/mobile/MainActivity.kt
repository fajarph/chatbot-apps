package com.chatbotai.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.chatbotai.mobile.ui.NetbotApp
import com.chatbotai.mobile.ui.components.LocalNetbotImageLoader

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Avatar butuh header Authorization; pakai ImageLoader bersama dari container.
            val container = remember { (applicationContext as NetbotApplication).container }
            CompositionLocalProvider(
                LocalNetbotImageLoader provides container.imageLoader,
            ) {
                NetbotApp()
            }
        }
    }
}
