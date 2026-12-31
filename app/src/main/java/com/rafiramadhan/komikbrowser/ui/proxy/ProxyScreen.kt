package com.rafiramadhan.komikbrowser.ui.proxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.proxy.ProxyTester
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.ui.components.AppEmptyState
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyScreen(
    proxies: List<ProxyConfig>,
    activeProxyId: String?,
    proxyEnabled: Boolean,
    onSetActive: (String?) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSave: (ProxyConfig) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit,
    tester: ProxyTester = ProxyTester(),
) {
    var showDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ProxyConfig?>(null) }
    val testResults = remember { mutableStateMapOf<String, Boolean>() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val selectedProxy = proxies.firstOrNull { it.id == activeProxyId }

    fun testProxy(proxy: ProxyConfig) {
        scope.launch {
            val result = tester.test(proxy)
            testResults[proxy.id] = result.isSuccess
            val message = result.fold(
                onSuccess = { "Proxy terhubung." },
                onFailure = { error ->
                    error.message?.takeIf { it.isNotBlank() } ?: "Tes proxy gagal."
                },
            )
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Proxy") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = {
                        editing = null
                        showDialog = true
                    },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Tambah proxy") },
                    modifier = Modifier.testTag("proxy-add-button"),
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Gunakan proxy untuk browser",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Switch(
                        checked = proxyEnabled,
                        onCheckedChange = { checked ->
                            onToggleEnabled(checked)
                        },
                        modifier = Modifier.testTag("proxy-enabled-toggle"),
                    )
                }
                if (proxyEnabled && selectedProxy == null) {
                    Text(
                        "Pilih proxy dulu.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (proxies.isEmpty()) {
                    AppEmptyState(
                        icon = Icons.Default.Public,
                        title = "Belum ada proxy.",
                        subtitle = "Tambahkan proxy HTTP, HTTPS, atau SOCKS5 untuk dipakai browser.",
                    )
                } else {
                    proxies.forEach { proxy ->
                        val isActive = proxy.id == activeProxyId && proxyEnabled
                        val testedOk = testResults[proxy.id]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(
                                1.dp,
                                if (proxy.id == activeProxyId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = proxy.id == activeProxyId,
                                        onClick = {
                                            onSetActive(proxy.id)
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                proxy.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            when {
                                                isActive -> StatusBadge("Aktif", StatusTone.Active)
                                                testedOk == true -> StatusBadge("Terhubung", StatusTone.Success)
                                                testedOk == false -> StatusBadge("Gagal", StatusTone.Error)
                                            }
                                        }
                                        Text(
                                            when (proxy.type) {
                                                ProxyType.SOCKS5 -> "SOCKS5"
                                                ProxyType.HTTPS -> "HTTPS"
                                                ProxyType.HTTP -> "HTTP"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Text(
                                            "${proxy.host}:${proxy.port}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontFamily = FontFamily.Monospace,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = { testProxy(proxy) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Tes")
                                    }
                                    TextButton(
                                        onClick = {
                                            editing = proxy
                                            showDialog = true
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Ubah")
                                    }
                                    TextButton(
                                        onClick = {
                                            onDelete(proxy.id)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Hapus")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (showDialog) {
            ProxyFormDialog(
                initial = editing,
                onDismiss = { showDialog = false },
                onSave = { proxy ->
                    onSave(proxy)
                },
                tester = tester,
            )
        }
    }
}
