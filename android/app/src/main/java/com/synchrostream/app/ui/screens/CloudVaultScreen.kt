package com.synchrostream.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.catch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synchrostream.app.data.model.ApiKeyEntity
import com.synchrostream.app.data.repository.ApiKeyRepository
import com.synchrostream.app.ui.theme.CyberCyan
import com.synchrostream.app.ui.theme.DarkBackground
import com.synchrostream.app.ui.theme.DarkSurface
import com.synchrostream.app.ui.theme.DarkSurfaceBorder
import com.synchrostream.app.ui.theme.DarkSurfaceElevated
import com.synchrostream.app.ui.theme.ElectricIndigo
import com.synchrostream.app.ui.theme.NeonAmber
import com.synchrostream.app.ui.theme.NeonEmerald
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudVaultScreen(
    userId: String
) {
    val context = LocalContext.current
    val repository = remember { ApiKeyRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isGuest = userId == "guest_preview_user"
    val guestDefaultKeys = remember {
        listOf(
            ApiKeyEntity(id = "demo_aws", userId = userId, keyName = "AWS S3 Sync Vault", cloudProvider = "AWS", maskedKey = "AKIA••••••••B4CDE", accessPolicy = "READ_WRITE_STORAGE", status = "ACTIVE"),
            ApiKeyEntity(id = "demo_gcp", userId = userId, keyName = "GCP BigQuery Streaming Node", cloudProvider = "GCP", maskedKey = "AIza••••••••09B", accessPolicy = "ANALYTICS_QUERY", status = "ACTIVE"),
            ApiKeyEntity(id = "demo_cf", userId = userId, keyName = "Cloudflare Edge Router", cloudProvider = "CLOUDFLARE", maskedKey = "cf_sec••••••••fac", accessPolicy = "EDGE_PROXY_DISPATCH", status = "ACTIVE")
        )
    }

    var liveApiKeys by remember(userId) { mutableStateOf<List<ApiKeyEntity>>(emptyList()) }
    var isKeysLoaded by remember(userId) { mutableStateOf(false) }
    var hasAttemptedSeed by remember(userId) { mutableStateOf(false) }
    var hasClonedBackup by remember(userId) { mutableStateOf(false) }
    val backendConfigured = remember { repository.isBackendConfigured() }

    suspend fun refreshVaultFromBackend() {
        if (!isGuest && backendConfigured) {
            repository.fetchApiKeysFromBackend(userId)
                .onSuccess { keys ->
                    liveApiKeys = keys
                    isKeysLoaded = true
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(
                        "Unable to load Cloudflare vault: ${err.localizedMessage ?: "error"}"
                    )
                }
        }
    }

    LaunchedEffect(userId, isGuest, backendConfigured) {
        if (isGuest) return@LaunchedEffect
        if (backendConfigured) {
            refreshVaultFromBackend()
            // Best-effort clone of any existing Firestore backup keys into Cloudflare D1 (encrypted blobs only).
            repository.observeApiKeys(userId)
                .catch { err ->
                    if (!isKeysLoaded) {
                        snackbarHostState.showSnackbar(
                            "Unable to read Firestore backup vault: ${err.localizedMessage ?: "permission denied"}"
                        )
                    }
                }
                .collect { backupKeys ->
                    if (isKeysLoaded && !hasClonedBackup && backupKeys.isNotEmpty()) {
                        hasClonedBackup = true
                        val existingIds = liveApiKeys.mapTo(mutableSetOf()) { it.id }
                        val missing = backupKeys.filter { it.id !in existingIds && it.encryptedKeyPayload.isNotBlank() }
                        if (missing.isNotEmpty()) {
                            repository.cloneKeysToBackend(missing)
                                .onSuccess { count ->
                                    if (count > 0) {
                                        refreshVaultFromBackend()
                                    }
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(
                                        "Backup vault sync failed: ${err.localizedMessage ?: "error"}"
                                    )
                                }
                        }
                    } else if (!isKeysLoaded && backupKeys.isNotEmpty()) {
                        liveApiKeys = backupKeys
                        isKeysLoaded = true
                    }
                }
        } else {
            repository.observeApiKeys(userId)
                .catch { err ->
                    snackbarHostState.showSnackbar(
                        "Unable to load vault keys: ${err.localizedMessage ?: "permission denied"}"
                    )
                }
                .collect { keys ->
                    liveApiKeys = keys
                    isKeysLoaded = true
                }
        }
    }

    val apiKeys = if (isGuest) guestDefaultKeys else liveApiKeys

    var showAddDialog by remember { mutableStateOf(false) }
    var selectedProviderFilter by remember { mutableStateOf("ALL") }
    var revealedKeyId by remember { mutableStateOf<String?>(null) }
    var decryptedKeyString by remember { mutableStateOf<String?>(null) }

    // Seed default keys once after the initial load reports empty.
    LaunchedEffect(isKeysLoaded, liveApiKeys.isEmpty(), isGuest, userId, backendConfigured) {
        if (!isGuest && isKeysLoaded && !hasAttemptedSeed && liveApiKeys.isEmpty()) {
            hasAttemptedSeed = true
            repository.addApiKey(
                userId = userId,
                keyName = "AWS S3 Sync Vault",
                cloudProvider = "AWS",
                rawKey = "AKIA9842F90812B4CDE",
                accessPolicy = "READ_WRITE_STORAGE"
            )
            repository.addApiKey(
                userId = userId,
                keyName = "GCP BigQuery Streaming Node",
                cloudProvider = "GCP",
                rawKey = "AIzaSy4189FA87DC09B",
                accessPolicy = "ANALYTICS_QUERY"
            )
            repository.addApiKey(
                userId = userId,
                keyName = "Cloudflare Edge Router",
                cloudProvider = "CLOUDFLARE",
                rawKey = "cf_sec_891240801dfac",
                accessPolicy = "EDGE_PROXY_DISPATCH"
            )
            refreshVaultFromBackend()
        }
    }

    val providers = listOf("ALL", "AWS", "GCP", "AZURE", "CLOUDFLARE", "ORACLE")
    val filteredKeys = if (selectedProviderFilter == "ALL") {
        apiKeys
    } else {
        apiKeys.filter { it.cloudProvider.equals(selectedProviderFilter, ignoreCase = true) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = CyberCyan,
                contentColor = Color.Black,
                modifier = Modifier.testTag("add_api_key_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add API Key")
            }
        },
        containerColor = DarkBackground
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                // Screen Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Multi-Cloud Vault",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Encrypted storage & dynamic key rotation",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ElectricIndigo.copy(alpha = 0.2f))
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = "Sync",
                            tint = CyberCyan,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Sync Status Overview Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Zero-Blocking Real-Time Sync Active",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = NeonEmerald
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "All keys are AES-GCM encrypted and synchronized across integrated cloud services with automated access audits and tamper verification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Provider Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(providers) { provider ->
                        val isSelected = selectedProviderFilter == provider
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSelected) CyberCyan else DarkSurface)
                                .clickable { selectedProviderFilter = provider }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = provider,
                                color = if (isSelected) Color.Black else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // Vault Key Items
            if (filteredKeys.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No API keys found for $selectedProviderFilter",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredKeys, key = { it.id }) { apiKey ->
                    ApiKeyCard(
                        apiKey = apiKey,
                        isRevealed = revealedKeyId == apiKey.id,
                        decryptedKey = decryptedKeyString,
                        onToggleReveal = {
                            if (revealedKeyId == apiKey.id) {
                                revealedKeyId = null
                                decryptedKeyString = null
                            } else if (isGuest || apiKey.encryptedKeyPayload.isBlank()) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Preview key cannot be revealed without an encrypted payload")
                                }
                            } else {
                                val decryptResult = repository.decryptApiKey(apiKey.encryptedKeyPayload)
                                decryptResult.onSuccess { plainKey ->
                                    revealedKeyId = apiKey.id
                                    decryptedKeyString = plainKey
                                }.onFailure { error ->
                                    revealedKeyId = null
                                    decryptedKeyString = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Unable to decrypt key: ${error.localizedMessage ?: "security verification failed"}"
                                        )
                                    }
                                }
                            }
                        },
                        onRotate = {
                            if (isGuest) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Sign in with Google to rotate vault keys.")
                                }
                            } else {
                                scope.launch {
                                    val result = repository.rotateApiKey(userId, apiKey)
                                    if (result.isSuccess) {
                                        if (revealedKeyId == apiKey.id) {
                                            revealedKeyId = null
                                            decryptedKeyString = null
                                        }
                                        refreshVaultFromBackend()
                                        snackbarHostState.showSnackbar("Key '${apiKey.keyName}' successfully rotated")
                                    } else {
                                        snackbarHostState.showSnackbar("Rotation failed: ${result.exceptionOrNull()?.localizedMessage ?: "error"}")
                                    }
                                }
                            }
                        },
                        onRevoke = {
                            if (isGuest) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Sign in with Google to revoke vault keys.")
                                }
                            } else {
                                scope.launch {
                                    val result = repository.revokeApiKey(userId, apiKey.id)
                                    if (result.isSuccess) {
                                        if (revealedKeyId == apiKey.id) {
                                            revealedKeyId = null
                                            decryptedKeyString = null
                                        }
                                        refreshVaultFromBackend()
                                        snackbarHostState.showSnackbar("Key '${apiKey.keyName}' marked as REVOKED")
                                    } else {
                                        snackbarHostState.showSnackbar("Revoke failed: ${result.exceptionOrNull()?.localizedMessage ?: "error"}")
                                    }
                                }
                            }
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        // Add Key Dialog
        if (showAddDialog) {
            AddApiKeyDialog(
                onDismiss = { showAddDialog = false },
                onAdd = { name, provider, key, policy ->
                    if (isGuest) {
                        scope.launch {
                            snackbarHostState.showSnackbar("Sign in with Google to save encrypted keys to the vault.")
                        }
                        showAddDialog = false
                    } else {
                        scope.launch {
                            val res = repository.addApiKey(
                                userId = userId,
                                keyName = name,
                                cloudProvider = provider,
                                rawKey = key,
                                accessPolicy = policy
                            )
                            if (res.isSuccess) {
                                refreshVaultFromBackend()
                                snackbarHostState.showSnackbar("API key added and encrypted in vault.")
                            } else {
                                snackbarHostState.showSnackbar("Error adding key: ${res.exceptionOrNull()?.localizedMessage ?: "error"}")
                            }
                            showAddDialog = false
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun ApiKeyCard(
    apiKey: ApiKeyEntity,
    isRevealed: Boolean,
    decryptedKey: String?,
    onToggleReveal: () -> Unit,
    onRotate: () -> Unit,
    onRevoke: () -> Unit
) {
    val statusColor = when (apiKey.status) {
        "ACTIVE" -> NeonEmerald
        "ROTATED" -> CyberCyan
        "EXPIRED" -> NeonAmber
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("api_key_card_${apiKey.id}"),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ElectricIndigo.copy(alpha = 0.25f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = apiKey.cloudProvider,
                            color = CyberCyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = apiKey.keyName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Status Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = apiKey.status,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Key Value Display
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkSurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isRevealed && decryptedKey != null) decryptedKey else apiKey.maskedKey,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = if (isRevealed) CyberCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    IconButton(
                        onClick = onToggleReveal,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle Reveal",
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Policy & Rotation Details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Policy: ${apiKey.accessPolicy}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Rotation: Every ${apiKey.rotationDays}d",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (apiKey.status == "ACTIVE") {
                    TextButton(
                        onClick = onRevoke,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Revoke", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                val isRevoked = apiKey.status == "REVOKED"
                Button(
                    onClick = onRotate,
                    enabled = !isRevoked,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricIndigo),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("rotate_key_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRevoked) "Revoked" else "Rotate Now", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun AddApiKeyDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, provider: String, key: String, policy: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedProvider by remember { mutableStateOf("AWS") }
    var rawKey by remember { mutableStateOf("") }
    var policy by remember { mutableStateOf("READ_WRITE_STORAGE") }

    val providers = listOf("AWS", "GCP", "AZURE", "CLOUDFLARE", "ORACLE", "OTHER")
    val policies = listOf("READ_ONLY", "READ_WRITE_STORAGE", "COMPUTE_DEPLOY", "FULL_ADMIN")

    val trimmedName = name.trim()
    val isNameTooLong = trimmedName.length > 100

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vault New Multi-Cloud API Key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Key Label / Service Name") },
                    singleLine = true,
                    isError = isNameTooLong,
                    supportingText = if (isNameTooLong) {
                        { Text("Key label must be 100 characters or fewer (${trimmedName.length}/100)") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Cloud Provider:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(providers) { p ->
                        val isSel = selectedProvider == p
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) CyberCyan else DarkSurfaceElevated)
                                .clickable { selectedProvider = p }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = p,
                                color = if (isSel) Color.Black else MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = rawKey,
                    onValueChange = { rawKey = it },
                    label = { Text("Raw API Key Secret") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Access Policy:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(policies) { pol ->
                        val isSel = policy == pol
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSel) ElectricIndigo else DarkSurfaceElevated)
                                .clickable { policy = pol }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = pol,
                                color = Color.White,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (trimmedName.isNotEmpty() && !isNameTooLong && rawKey.isNotBlank()) {
                        onAdd(trimmedName, selectedProvider, rawKey, policy)
                    }
                },
                enabled = trimmedName.isNotEmpty() && !isNameTooLong && rawKey.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
            ) {
                Text("Encrypt & Vault")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        containerColor = DarkSurface
    )
}
