package com.rafiramadhan.komikbrowser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.rafiramadhan.komikbrowser.ui.KomikBrowserApp
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KomikBrowserTheme {
                KomikBrowserApp()
            }
        }
    }
}
