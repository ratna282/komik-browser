package com.rafiramadhan.komikbrowser.ui.browser

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import com.rafiramadhan.komikbrowser.ui.theme.semantic
import kotlinx.coroutines.delay

/** Tampilan ringkas URL: domain tegas tanpa skema/www, path tetap terlihat. */
internal fun compactAddress(address: String): String {
    val trimmed = address.trim()
    if (trimmed.isEmpty()) return ""
    val withoutScheme = trimmed
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("HTTPS://")
        .removePrefix("HTTP://")
    return withoutScheme.removePrefix("www.").trimEnd('/')
}

private data class OmniboxSuggestion(val url: String, val title: String)

@Composable
fun BrowserToolbar(
    address: String,
    onAddressChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    loading: Boolean,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    bookmarked: Boolean,
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onReloadOrStop: () -> Unit,
    onBookmarkClick: () -> Unit,
    onTabsClick: () -> Unit,
    modifier: Modifier = Modifier,
    siteHost: String? = null,
    adblockEnabled: Boolean = false,
    siteWhitelisted: Boolean = false,
    onToggleSiteWhitelist: () -> Unit = {},
    onOpenAdblockSettings: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    bookmarks: List<Bookmark> = emptyList(),
    recentHistory: List<HistoryEntry> = emptyList(),
    onNewTab: () -> Unit = {},
    onReadingMode: () -> Unit = {},
    menuContent: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    var clipboardText by remember { mutableStateOf("") }
    var siteMenuOpen by remember { mutableStateOf(false) }
    var progressVisible by remember { mutableStateOf(loading) }

    LaunchedEffect(loading) {
        if (loading) {
            progressVisible = true
        } else if (progressVisible) {
            delay(220)
            progressVisible = false
        }
    }

    LaunchedEffect(focused) {
        clipboardText = if (focused) readClipboardText(context) else ""
    }

    val displayedAddress = if (focused) address else compactAddress(address)
    val leadingShield = !focused && adblockEnabled && siteHost != null
    val suggestions = remember(address, focused, bookmarks, recentHistory) {
        if (!focused) {
            emptyList()
        } else {
            val query = address.trim().lowercase()
            (bookmarks.map { OmniboxSuggestion(it.url, it.title) } +
                recentHistory.map { OmniboxSuggestion(it.url, it.title) })
                .filter { item ->
                    query.isEmpty() ||
                        item.url.lowercase().contains(query) ||
                        item.title.lowercase().contains(query)
                }
                .distinctBy { it.url }
                .take(3)
        }
    }

    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = displayedAddress,
                onValueChange = onAddressChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("url-input")
                    .onFocusChanged {
                        if (focused != it.isFocused) {
                            focused = it.isFocused
                            onFocusChanged(it.isFocused)
                        }
                    },
                decorationBox = { innerTextField ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                CircleShape,
                            )
                            .border(
                                width = 1.dp,
                                color = if (focused) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = CircleShape,
                            )
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (leadingShield) {
                            Box {
                                IconButton(
                                    onClick = { siteMenuOpen = true },
                                    modifier = Modifier.size(48.dp).testTag("omnibox-shield"),
                                ) {
                                    Icon(
                                        Icons.Default.Security,
                                        contentDescription = "Status adblock situs",
                                        tint = if (siteWhitelisted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = siteMenuOpen,
                                    onDismissRequest = { siteMenuOpen = false },
                                ) {
                                    Text(
                                        siteHost.orEmpty(),
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                    Text(
                                        if (siteWhitelisted) {
                                            "Situs ini diizinkan menampilkan iklan."
                                        } else {
                                            "Iklan diblokir di situs ini."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp),
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (siteWhitelisted) {
                                                    "Blokir iklan di situs ini"
                                                } else {
                                                    "Izinkan situs ini"
                                                },
                                            )
                                        },
                                        onClick = {
                                            siteMenuOpen = false
                                            onToggleSiteWhitelist()
                                        },
                                        modifier = Modifier.testTag("omnibox-site-toggle"),
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Buka Adblock & DNS") },
                                        onClick = {
                                            siteMenuOpen = false
                                            onOpenAdblockSettings()
                                        },
                                        modifier = Modifier.testTag("omnibox-site-settings"),
                                    )
                                }
                            }
                        } else {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                when {
                                    focused && address.isBlank() -> Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    address.startsWith("https://", ignoreCase = true) -> Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "Koneksi aman",
                                        tint = MaterialTheme.semantic.success,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    else -> Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (displayedAddress.isEmpty()) {
                                Text(
                                    "Cari atau alamat",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            innerTextField()
                        }
                        if (focused && address.isNotEmpty()) {
                            IconButton(
                                onClick = { onAddressChange("") },
                                modifier = Modifier.size(48.dp).testTag("url-clear"),
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Hapus alamat",
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onReloadOrStop,
                                modifier = Modifier.size(48.dp).testTag("nav-reload-stop"),
                            ) {
                                if (loading) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Hentikan",
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Muat ulang",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                },
            )
            IconButton(
                onClick = onTabsClick,
                modifier = Modifier.size(48.dp).testTag("tab-count-button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tab,
                        contentDescription = "Daftar tab",
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        tabCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = onMenuOpen,
                    modifier = Modifier.size(48.dp).testTag("menu-button"),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = onMenuDismiss) {
                    menuContent()
                }
            }
        }

        AnimatedVisibility(visible = focused) {
            Surface(
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 6.dp),
            ) {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    if (clipboardText.isNotBlank()) {
                        Surface(
                            onClick = {
                                val pasted = clipboardText
                                onAddressChange(pasted)
                                onOpenUrl(pasted)
                            },
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("omnibox-paste-open"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Tempel & Buka",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    clipboardText,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    suggestions.forEachIndexed { index, suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onOpenUrl(suggestion.url) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("omnibox-suggestion-$index"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DomainMonogram(suggestion.url, size = 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    suggestion.title.ifBlank { suggestion.url },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    compactAddress(suggestion.url),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBackClick,
                enabled = canGoBack,
                modifier = Modifier.weight(1f).height(48.dp).testTag("nav-back"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Halaman sebelumnya")
            }
            IconButton(
                onClick = onForwardClick,
                enabled = canGoForward,
                modifier = Modifier.weight(1f).height(48.dp).testTag("nav-forward"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Halaman berikutnya")
            }
            IconButton(
                onClick = onBookmarkClick,
                modifier = Modifier.weight(1f).height(48.dp).testTag("bookmark-button"),
            ) {
                Icon(
                    if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Bookmark",
                )
            }
            IconButton(
                onClick = onReadingMode,
                modifier = Modifier.weight(1f).height(48.dp).testTag("reading-mode-button"),
            ) {
                Icon(Icons.Default.MenuBook, contentDescription = "Mode baca layar penuh")
            }
            IconButton(
                onClick = onNewTab,
                modifier = Modifier.weight(1f).height(48.dp).testTag("nav-new-tab"),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tab baru")
            }
        }

        AnimatedVisibility(
            visible = progressVisible,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
        ) {
            LinearProgressIndicator(
                progress = { if (loading) progress.coerceIn(0, 100) / 100f else 1f },
                modifier = Modifier.fillMaxWidth().height(2.5.dp).testTag("progress-bar"),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}

private fun readClipboardText(context: Context): String {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = clipboard?.primaryClip ?: return ""
    if (clip.itemCount <= 0) return ""
    return runCatching { clip.getItemAt(0).coerceToText(context)?.toString().orEmpty().trim() }
        .getOrDefault("")
}
