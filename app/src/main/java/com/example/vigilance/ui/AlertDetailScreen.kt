package com.example.vigilance.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.History
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertDetailScreen(
    alert: VigilanceAlertEntity?,
    matches: List<VigilanceAlertMatchEntity>,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit,
    onDismissAlert: (String) -> Unit,
    onConfirmBatchNumber: (medicationId: Int, batchNumber: String) -> Unit,
    relatedAlerts: List<VigilanceAlertEntity> = emptyList(),
    onOpenRelatedAlert: (String) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var batchDialogMed by remember { mutableStateOf<VigilanceAlertMatchEntity?>(null) }
    var batchInput by remember { mutableStateOf("") }
    var showPriorityExplanation by remember { mutableStateOf(false) }

    LaunchedEffect(alert?.alertId) {
        if (alert != null && !alert.isRead) {
            onMarkRead(alert.alertId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Détail de l'alerte", maxLines = 1) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("alert_detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (alert == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Alerte introuvable ou archivée.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            return@Scaffold
        }

        val regulatoryLabel = when (alert.regulatoryStatus) {
            "OFFICIAL_DECISION" -> "Décision réglementaire officielle (ANSM / EMA / Autorités)"
            "OFFICIAL_COMMUNICATION" -> "Communication officielle de sécurité"
            "INDEPENDENT_EVALUATION" -> "Évaluation scientifique indépendante (Prescrire) — distincte d'une décision ANSM/EMA"
            "SCIENTIFIC_SIGNAL" -> "Signal / publication scientifique"
            else -> alert.regulatoryStatus
        }

        val topMatchLevel = matches.maxByOrNull { it.levelEnum.rank }?.levelEnum
        val displayPriority = effectivePriorityForMatch(alert.priorityEnum, topMatchLevel)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .testTag("alert_detail_screen"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        PharmaceuticalFormThumbnail(
                            forms = alert.pharmaceuticalForms,
                            routes = alert.administrationRoutes,
                            contentDescriptionLabel = alert.medicationNames.firstOrNull() ?: alert.title
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PriorityBadge(
                                    priority = displayPriority,
                                    onClick = { showPriorityExplanation = true },
                                    modifier = Modifier.testTag("detail_priority_badge")
                                )
                                CategoryPill(category = alert.categoryEnum)
                            }
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "${alert.sourceName} • Publié le ${formatVigilanceShortDate(alert.sourcePublicationDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$regulatoryLabel • ${alert.verificationEnum.labelFr}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    if (!alert.isActive) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_withdrawn_history_notice")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = "Historique de retrait",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Retrait du bilan : un retrait ne prouve pas l'absence de risque.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (matches.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Correspondance avec vos traitements",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        matches.forEach { match ->
                            MatchLevelBanner(match = match)
                            if (match.requiresBatchVerification || alert.affectedBatchNumbers.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        batchInput = ""
                                        batchDialogMed = match
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("alert_verify_batch_button_${match.medicationId}"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Vérifier / saisir le numéro de lot pour ${match.medicationName}")
                                }
                            }
                        }
                    }
                }
            }

            item {
                DetailSectionCard(title = "Résumé structuré") {
                    Text(
                        text = alert.summary.substringBefore("\n\nInformation issue de sources").trim(),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (alert.officialInstructions.isNotBlank()) {
                item {
                    DetailSectionCard(
                        title = "Conduite à tenir",
                        highlight = true
                    ) {
                        Text(
                            text = alert.officialInstructions,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (alert.reportedRisks.isNotBlank()) {
                item {
                    DetailSectionCard(title = "Risques signalés") {
                        Text(
                            text = alert.reportedRisks,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            item {
                DetailSectionCard(title = "Spécialités & identifiants concernés") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DetailRow("Médicaments", alert.medicationNames.joinToString(", "))
                        DetailRow("Substances (DCI)", alert.activeIngredients.joinToString(", "))
                        DetailRow("Codes CIS", alert.cisCodes.joinToString(", "))
                        DetailRow("Codes CIP13", alert.cip13Codes.joinToString(", "))
                        DetailRow("Dosages", alert.strengths.joinToString(", "))
                        DetailRow("Formes", alert.pharmaceuticalForms.joinToString(", "))
                        DetailRow("Voies d'administration", alert.administrationRoutes.joinToString(", "))
                        DetailRow("Lots concernés", alert.affectedBatchNumbers.joinToString(", "))
                        DetailRow("Péremptions concernées", alert.affectedExpiryDates.joinToString(", "))
                        DetailRow("Populations ciblées", alert.affectedPopulations.joinToString(", "))
                        DetailRow("Périmètre géographique", alert.geographicScope)
                    }
                }
            }

            item {
                DetailSectionCard(title = "Sources officielles & références") {
                    val links = (listOf(alert.sourceUrl) + alert.evidenceReferences)
                        .map { it.trim() }
                        .filter { it.startsWith("http") }
                        .distinct()
                    if (links.isEmpty()) {
                        Text(
                            text = "Lien source non disponible hors ligne.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            links.forEachIndexed { idx, url ->
                                OutlinedButton(
                                    onClick = {
                                        runCatching { uriHandler.openUri(url) }.onFailure {
                                            Toast.makeText(context, "Impossible d'ouvrir le lien.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("alert_source_link_$idx"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = url,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (relatedAlerts.isNotEmpty()) {
                item {
                    DetailSectionCard(title = "Autres fiches liées à cette substance") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            relatedAlerts.forEach { rel ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { onOpenRelatedAlert(rel.alertId) }
                                        .testTag("related_alert_${rel.alertId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rel.title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${rel.sourceName} • ${rel.categoryEnum.labelFr}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        PriorityBadge(priority = rel.priorityEnum, compact = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!alert.isRead) {
                        FilledTonalButton(
                            onClick = { onMarkRead(alert.alertId) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_mark_read_button")
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Marquer comme lue")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onDismissAlert(alert.alertId)
                            onBack()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("detail_dismiss_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Masquer cette alerte")
                    }
                }
            }

            item {
                MedicalDisclaimerCard()
            }
        }
    }

    if (showPriorityExplanation && alert != null) {
        val topMatchLevel = matches.maxByOrNull { it.levelEnum.rank }?.levelEnum
        PriorityExplanationDialog(
            alert = alert,
            matchLevel = topMatchLevel,
            onDismiss = { showPriorityExplanation = false },
            onOpenDetail = { showPriorityExplanation = false }
        )
    }

    batchDialogMed?.let { match ->
        AlertDialog(
            onDismissRequest = { batchDialogMed = null },
            title = { Text("Vérifier le numéro de lot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Saisissez le numéro de lot inscrit sur la boîte de ${match.medicationName} pour vérifier s'il est concerné par le rappel.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = batchInput,
                        onValueChange = { batchInput = it },
                        label = { Text("Numéro de lot (ex : LOT2026A)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("batch_number_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (batchInput.isNotBlank()) {
                            onConfirmBatchNumber(match.medicationId, batchInput)
                            batchDialogMed = null
                        }
                    },
                    enabled = batchInput.isNotBlank(),
                    modifier = Modifier.testTag("confirm_batch_button")
                ) {
                    Text("Vérifier")
                }
            },
            dismissButton = {
                TextButton(onClick = { batchDialogMed = null }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun DetailSectionCard(
    title: String,
    highlight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isNotBlank()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$label :",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.42f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(0.58f)
            )
        }
    }
}
