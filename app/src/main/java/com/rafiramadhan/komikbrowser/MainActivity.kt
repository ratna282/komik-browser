package com.rafiramadhan.komikbrowser

import android.content.Context
import android.content.Intent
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
import com.rafiramadhan.komikbrowser.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    internal val appViewModel: AppViewModel by viewModels {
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
            val settings = appViewModel.settings
            KomikBrowserTheme(
                themeMode = ThemeMode.fromId(settings.themeMode),
                dynamicColor = settings.dynamicColor,
            ) {
                KomikBrowserApp(viewModel = appViewModel)
            }
        }
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when {
            action == Intent.ACTION_VIEW -> intent.data?.let { uri ->
                if (intent.type?.startsWith("text/plain") == true || uri.scheme in setOf("file", "content")) {
                    appViewModel.openLocalTextTab(uri.toString())
                }
            }
            action == Intent.ACTION_SEND && intent.type?.startsWith("text/plain") == true -> {
                @Suppress("DEPRECATION")
                val stream = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    stream != null -> appViewModel.openLocalTextTab(stream.toString())
                    !text.isNullOrBlank() -> appViewModel.openLocalText("Teks dibagikan", text)
                }
            }
        }
    }
}
