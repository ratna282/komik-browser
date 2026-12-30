package com.rafiramadhan.komikbrowser

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.rafiramadhan.komikbrowser.settings.SharedPrefsStore
import com.rafiramadhan.komikbrowser.ui.AppViewModel
import com.rafiramadhan.komikbrowser.ui.KomikBrowserApp
import com.rafiramadhan.komikbrowser.ui.theme.KomikBrowserTheme

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val prefs = getSharedPreferences("komik_browser", Context.MODE_PRIVATE)
                return AppViewModel(SharedPrefsStore(prefs), applicationContext) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            KomikBrowserTheme {
                KomikBrowserApp(viewModel = appViewModel)
            }
        }
    }
}
