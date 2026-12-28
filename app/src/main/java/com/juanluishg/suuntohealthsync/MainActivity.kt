package com.juanluishg.suuntohealthsync

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.juanluishg.suuntohealthsync.data.SuuntoAuthClient
import com.juanluishg.suuntohealthsync.data.TokenStore
import com.juanluishg.suuntohealthsync.health.HealthConnectRepository
import com.juanluishg.suuntohealthsync.sync.SyncScheduler
import com.juanluishg.suuntohealthsync.ui.theme.SuuntoHealthSyncTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val authClient = SuuntoAuthClient()
    private lateinit var tokenStore: TokenStore
    private var authMessage by mutableStateOf<String?>(null)
    private var isLoggedIn by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tokenStore = TokenStore(this)
        isLoggedIn = tokenStore.isLoggedIn()
        handleOAuthIntent(intent)

        enableEdgeToEdge()
        setContent {
            SuuntoHealthSyncTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SyncScreen(
                        modifier = Modifier.padding(innerPadding),
                        isConfigured = authClient.isConfigured(),
                        isLoggedIn = isLoggedIn,
                        authMessage = authMessage,
                        onLoginClick = {
                            runCatching {
                                val uri = authClient.buildAuthorizeUri()
                                startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }.onFailure {
                                authMessage = "Error abriendo login: ${it.message}"
                            }
                        },
                        onLogoutClick = {
                            tokenStore.clearTokens()
                            isLoggedIn = false
                            authMessage = "Sesión cerrada"
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "suuntohealthsync" || data.host != "oauth") return

        val error = data.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = data.getQueryParameter("error_description").orEmpty()
            authMessage = "Login cancelado/error: $error ${desc}".trim()
            return
        }

        val code = data.getQueryParameter("code") ?: return
        authMessage = "Obteniendo token de Suunto..."
        lifecycleScope.launch {
            runCatching {
                val tokens = authClient.exchangeCodeForTokens(code)
                tokenStore.saveTokens(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    expiresAtMillis = tokens.expiresAtMillis
                )
            }.onSuccess {
                isLoggedIn = true
                authMessage = "Sesión de Suunto conectada correctamente"
            }.onFailure {
                authMessage = "Error obteniendo token: ${it.message}"
            }
        }
    }
}

private enum class SyncRange(val label: String, val daysBack: Int) {
    LAST_2_DAYS("Hoy y ayer", 1),
    LAST_7_DAYS("Últimos 7 días", 6),
    LAST_14_DAYS("Últimos 14 días", 13),
    LAST_30_DAYS("Último mes (30 días)", 29),
    LAST_90_DAYS("Últimos 3 meses (90 días)", 89)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncScreen(
    modifier: Modifier = Modifier,
    isConfigured: Boolean,
    isLoggedIn: Boolean,
    authMessage: String?,
    onLoginClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { TokenStore(context) }
    val repo = remember { HealthConnectRepository(context) }

    var hasPermission by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Comprobando Health Connect...") }
    var lastSyncStatus by remember { mutableStateOf(store.loadLastSyncStatus()) }
    var selectedRange by remember { mutableStateOf(SyncRange.LAST_2_DAYS) }
    var rangeMenuExpanded by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        hasPermission = repo.permissions.all { it in granted }
        statusText = if (hasPermission) "Permiso WRITE_STEPS concedido" else "Permiso denegado"
    }

    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(TokenStore.PREFS_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == TokenStore.KEY_LAST_SYNC_STATUS) {
                lastSyncStatus = store.loadLastSyncStatus()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (!repo.isAvailable()) {
            statusText = "Health Connect no disponible en este dispositivo"
        } else {
            hasPermission = repo.hasWritePermission()
            statusText = if (hasPermission) "Listo para sincronizar" else "Falta permiso WRITE_STEPS"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Suunto -> Health Connect", style = MaterialTheme.typography.headlineSmall)
        Text(statusText, style = MaterialTheme.typography.bodyMedium)

        Text(
            text = if (isConfigured) {
                "Config: suunto.properties cargado"
            } else {
                "Config: rellena suunto.properties (subscription key, client ID y secret) y recompila"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (isConfigured) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            }
        )

        Text(
            text = if (isLoggedIn) "Cuenta Suunto: Conectada" else "Cuenta Suunto: No conectada",
            style = MaterialTheme.typography.bodyMedium
        )

        authMessage?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        lastSyncStatus?.let {
            Text(
                text = "Última sync: $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!isLoggedIn) {
            Button(
                onClick = onLoginClick,
                enabled = isConfigured,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Iniciar sesión con Suunto")
            }
        } else {
            OutlinedButton(
                onClick = onLogoutClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cerrar sesión de Suunto")
            }
        }

        Button(
            onClick = { permissionLauncher.launch(repo.permissions) },
            enabled = repo.isAvailable(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (hasPermission) "Permiso concedido" else "Solicitar permiso WRITE_STEPS")
        }

        ExposedDropdownMenuBox(
            expanded = rangeMenuExpanded,
            onExpandedChange = { rangeMenuExpanded = it }
        ) {
            OutlinedTextField(
                value = selectedRange.label,
                onValueChange = {},
                readOnly = true,
                label = { Text("Rango a sincronizar") },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = rangeMenuExpanded)
                },
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = rangeMenuExpanded,
                onDismissRequest = { rangeMenuExpanded = false }
            ) {
                SyncRange.entries.forEach { range ->
                    DropdownMenuItem(
                        text = { Text(range.label) },
                        onClick = {
                            selectedRange = range
                            rangeMenuExpanded = false
                        }
                    )
                }
            }
        }

        Button(
            onClick = {
                SyncScheduler.runNow(context, selectedRange.daysBack)
                statusText = "Sincronización manual encolada (${selectedRange.label})"
            },
            enabled = hasPermission && isLoggedIn && isConfigured,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Sincronizar ahora")
        }

        Button(
            onClick = {
                SyncScheduler.schedulePeriodic(context)
                statusText = "Sincronización periódica (1 h) activada"
            },
            enabled = hasPermission && isLoggedIn && isConfigured,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Activar cada 1 hora")
        }
    }
}
