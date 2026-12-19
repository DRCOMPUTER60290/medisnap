package com.example.vigilance.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.FirestoreReviewQueueItemDto
import com.example.vigilance.model.VigilanceSourceEntity
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VigilanceAdminScreen(
    adminState: AdminConsoleState,
    sources: List<VigilanceSourceEntity>,
    currentUser: FirebaseUser?,
    onLoadAdminData: () -> Unit,
    onToggleSource: (sourceId: String, enabled: Boolean, frequencyHours: Int) -> Unit,
    onResolveReview: (
        item: FirestoreReviewQueueItemDto,
        newStatus: String,
        cisCsv: String,
        cipCsv: String,
        priority: AlertPriority,
        note: String
    ) -> Unit,
    onSignInGoogle: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(adminState.isAdmin) {
        if (adminState.isAdmin) {
            onLoadAdminData()
        }
    }

    var editingItem by remember { mutableStateOf<FirestoreReviewQueueItemDto?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Supervision Vigilance") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    if (adminState.isAdmin) {
                        IconButton(onClick = onLoadAdminData) {
                            Icon(Icons.Default.Refresh, contentDescription = "Actualiser les journaux")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .testTag("vigilance_admin_screen"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!adminState.adminMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = adminState.adminMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                }
            }

            if (currentUser == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Connexion Google requise",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Connectez le compte administrateur autorisé pour gérer les sources distantes et la file de relecture humaine.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = onSignInGoogle,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_google_signin_button")
                            ) {
                                Text("Se connecter avec Google")
                            }
                        }
                    }
                }
            } else if (!adminState.isAdmin) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_readonly_notice")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Mode consultation seule",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Connecté en tant que ${currentUser.email}. Seul l'administrateur vérifié peut modifier les sources distantes ou valider la file d'attente IA.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            if (adminState.isAdmin && adminState.globalConfig != null) {
                item {
                    val cfg = adminState.globalConfig
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Quotas Gemini & Disjoncteur",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Jetons utilisés aujourd'hui : ${cfg.geminiTokensUsedToday} / ${cfg.geminiDailyTokenBudget}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            val progress = if (cfg.geminiDailyTokenBudget > 0) {
                                (cfg.geminiTokensUsedToday.toFloat() / cfg.geminiDailyTokenBudget.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text(
                                text = if (cfg.circuitBreakerOpen) {
                                    "Disjoncteur OUVERT : appels Gemini suspendus jusqu'au prochain cycle."
                                } else {
                                    "Disjoncteur fermé • Backoff par défaut : ${cfg.defaultBackoffMinutes} min"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cfg.circuitBreakerOpen) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            if (adminState.isAdmin) {
                item {
                    Text(
                        text = "File de validation humaine (${adminState.reviewQueue.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (adminState.reviewQueue.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                            Text(
                                text = "Aucune alerte IA en attente de relecture humaine.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(adminState.reviewQueue, key = { it.reviewId }) { item ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${item.sourceId} • ${item.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    PriorityBadge(priority = AlertPriority.fromRaw(item.priority))
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.reason.isNotBlank()) {
                                    Text(
                                        text = "Motif : ${item.reason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            onResolveReview(
                                                item,
                                                "APPROVED",
                                                item.cisCodes.joinToString(","),
                                                item.cip13Codes.joinToString(","),
                                                AlertPriority.fromRaw(item.priority),
                                                "Validé depuis la console mobile"
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_approve_${item.reviewId}")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Approuver")
                                    }
                                    OutlinedButton(
                                        onClick = { editingItem = item },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Modifier")
                                    }
                                    TextButton(
                                        onClick = {
                                            onResolveReview(
                                                item,
                                                "REJECTED",
                                                item.cisCodes.joinToString(","),
                                                item.cip13Codes.joinToString(","),
                                                AlertPriority.fromRaw(item.priority),
                                                "Rejeté lors de la relecture"
                                            )
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_reject_${item.reviewId}")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Rejeter")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Sources de veille (${sources.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(sources, key = { it.sourceId }) { source ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Statut : ${source.status} • Fréquence : ${source.frequencyHours}h",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (source.lastErrorMessage.isNotBlank()) {
                                    Text(
                                        text = "Dernière erreur : ${source.lastErrorMessage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (adminState.isAdmin) {
                                Switch(
                                    checked = source.enabled,
                                    onCheckedChange = { enabled ->
                                        onToggleSource(source.sourceId, enabled, source.frequencyHours)
                                    },
                                    modifier = Modifier.testTag("admin_source_switch_${source.sourceId}")
                                )
                            }
                        }
                        if (adminState.isAdmin) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(1, 6, 24, 168)) { freq ->
                                    FilterChip(
                                        selected = source.frequencyHours == freq,
                                        onClick = { onToggleSource(source.sourceId, source.enabled, freq) },
                                        label = { Text(if (freq == 168) "7j" else "${freq}h") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (adminState.isAdmin && adminState.syncLogs.isNotEmpty()) {
                item {
                    Text(
                        text = "Journaux de collecte récents",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(adminState.syncLogs.take(20), key = { it.logId }) { log ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "[${log.level}] ${log.sourceId} • HTTP ${log.httpStatus} • ${log.durationMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = log.message,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { target ->
        var cisCsv by remember(target.reviewId) { mutableStateOf(target.cisCodes.joinToString(", ")) }
        var cipCsv by remember(target.reviewId) { mutableStateOf(target.cip13Codes.joinToString(", ")) }
        var note by remember(target.reviewId) { mutableStateOf(target.reviewNote) }
        var selectedPriority by remember(target.reviewId) { mutableStateOf(AlertPriority.fromRaw(target.priority)) }

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Modifier avant validation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cisCsv,
                        onValueChange = { cisCsv = it },
                        label = { Text("Codes CIS (séparés par virgule)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = cipCsv,
                        onValueChange = { cipCsv = it },
                        label = { Text("Codes CIP13 (séparés par virgule)") },
                        singleLine = true
                    )
                    Text("Priorité :", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AlertPriority.entries.filter { it != AlertPriority.UNKNOWN }) { p ->
                            FilterChip(
                                selected = selectedPriority == p,
                                onClick = { selectedPriority = p },
                                label = { Text(p.labelFr) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note de relecture") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResolveReview(target, "APPROVED", cisCsv, cipCsv, selectedPriority, note)
                        editingItem = null
                    }
                ) {
                    Text("Valider")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) {
                    Text("Annuler")
                }
            }
        )
    }
}
