package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.api.PrescriptionScanResult
import com.example.data.api.PrescriptionScannerService
import com.example.data.repository.PrescriptionAction
import com.example.data.repository.PrescriptionApplySummary
import com.example.data.repository.PrescriptionProposal
import com.example.ui.theme.PremiumBlueGradient
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity

internal fun LazyListScope.prescriptionScanItems(
    selectedBitmap: Bitmap?,
    isAnalyzing: Boolean,
    prescriptionResult: PrescriptionScanResult?,
    proposals: List<PrescriptionProposal>,
    previewAlertsByProposalId: Map<String, List<Pair<VigilanceAlertEntity, MatchLevel>>>,
    applySummary: PrescriptionApplySummary?,
    isApplying: Boolean,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    onLoadDemoPrescription: () -> Unit,
    onResetResult: () -> Unit,
    onUpdateProposal: (PrescriptionProposal) -> Unit,
    onOpenVigilanceAlert: (String) -> Unit,
    onRequestApplyConfirmation: () -> Unit,
    onNavigateToDashboard: () -> Unit,
    onNavigateToMedications: () -> Unit
) {
    item(key = "rx_scan_card") {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
                .testTag("rx_scan_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = !isAnalyzing) { onCameraClick() }
                        .testTag("rx_camera_preview_box"),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedBitmap != null) {
                        Image(
                            bitmap = selectedBitmap.asImageBitmap(),
                            contentDescription = "Photo de l'ordonnance",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(PremiumBlueGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Description,
                                    contentDescription = "Scanner une ordonnance",
                                    modifier = Modifier.size(30.dp),
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Photographiez votre ordonnance",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Détecte ajouts, changements de doses, horaires et retraits",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isAnalyzing) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Lecture de l'ordonnance en cours...",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCameraClick,
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("rx_take_photo_button"),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isAnalyzing
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photographier")
                    }

                    OutlinedButton(
                        onClick = onGalleryClick,
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                            .testTag("rx_import_image_button"),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isAnalyzing
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Galerie")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onAnalyzeClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rx_analyze_button"),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isAnalyzing
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (selectedBitmap != null) "Relancer IA" else "Analyser")
                    }

                    OutlinedButton(
                        onClick = onLoadDemoPrescription,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rx_demo_button"),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isAnalyzing
                    ) {
                        Text("Exemple démo")
                    }
                }
            }
        }
    }

    if (applySummary != null) {
        item(key = "rx_apply_success") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rx_apply_success_banner")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = buildString {
                                append("Traitement mis à jour : ")
                                append("${applySummary.addedCount} ajout(s), ")
                                append("${applySummary.updatedCount} maj, ")
                                append("${applySummary.archivedCount} archivé(s).")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = "Vos prises du jour ont été actualisées automatiquement (l'historique des prises déjà validées est conservé).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onNavigateToDashboard,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rx_go_dashboard_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Programme du jour")
                        }
                        OutlinedButton(
                            onClick = onNavigateToMedications,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rx_go_medications_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Traitements")
                        }
                    }
                }
            }
        }
    }

    if (prescriptionResult != null) {
        item(key = "rx_result_header") {
            PrescriptionResultHeaderCard(
                result = prescriptionResult,
                selectedCount = proposals.count { it.selected },
                onReset = onResetResult
            )
        }

        if (proposals.isNotEmpty()) {
            val activeProposals = proposals.filter { it.action != PrescriptionAction.SUGGEST_ARCHIVE }
            val archiveProposals = proposals.filter { it.action == PrescriptionAction.SUGGEST_ARCHIVE }

            items(activeProposals, key = { it.id }) { proposal ->
                PrescriptionProposalCard(
                    proposal = proposal,
                    alerts = previewAlertsByProposalId[proposal.id].orEmpty(),
                    onUpdateProposal = onUpdateProposal,
                    onOpenVigilanceAlert = onOpenVigilanceAlert
                )
            }

            if (archiveProposals.isNotEmpty()) {
                item(key = "rx_archive_section_header") {
                    Text(
                        text = "Traitements actuels non mentionnés (${archiveProposals.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        text = "Décochés par sécurité : cochez uniquement si votre médecin a arrêté ce médicament.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                items(archiveProposals, key = { it.id }) { proposal ->
                    PrescriptionProposalCard(
                        proposal = proposal,
                        alerts = previewAlertsByProposalId[proposal.id].orEmpty(),
                        onUpdateProposal = onUpdateProposal,
                        onOpenVigilanceAlert = onOpenVigilanceAlert
                    )
                }
            }

            item(key = "rx_apply_action") {
                val addCount = proposals.count { it.selected && it.action == PrescriptionAction.ADD_NEW }
                val updateCount = proposals.count {
                    it.selected && (it.action == PrescriptionAction.UPDATE_EXISTING || it.action == PrescriptionAction.UNCHANGED)
                }
                val archiveCount = proposals.count { it.selected && it.action == PrescriptionAction.SUGGEST_ARCHIVE }
                val totalSelected = addCount + updateCount + archiveCount

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Vérifiez toujours les noms, dosages et horaires avec votre ordonnance papier et votre pharmacien avant de valider.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onRequestApplyConfirmation,
                        enabled = totalSelected > 0 && !isApplying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("rx_apply_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mise à jour...")
                        } else {
                            Icon(Icons.Default.Update, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (totalSelected > 0) {
                                    "Appliquer ($addCount ajout, $updateCount maj, $archiveCount arrêt)"
                                } else {
                                    "Sélectionnez au moins un médicament"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrescriptionResultHeaderCard(
    result: PrescriptionScanResult,
    selectedCount: Int,
    onReset: () -> Unit
) {
    val isError = result.errorMessage != null
    val bgColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer
        result.isAiVerified -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val fgColor = when {
        isError -> MaterialTheme.colorScheme.onErrorContainer
        result.isAiVerified -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rx_result_header_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = fgColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                isError -> "Analyse de l'ordonnance échouée"
                                result.isDemoMode -> "Ordonnance de démonstration"
                                else -> "Ordonnance analysée (${result.items.size} ligne(s))"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = fgColor
                        )
                        if (result.modelUsedLabel.isNotBlank() && !isError) {
                            Text(
                                text = "Source : ${result.modelUsedLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = fgColor.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("rx_reset_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Réinitialiser l'ordonnance", tint = fgColor)
                }
            }

            if (isError) {
                Text(
                    text = result.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = fgColor
                )
            } else {
                val meta = listOfNotNull(
                    result.prescriberName.takeIf { it.isNotBlank() },
                    result.prescriptionDate.takeIf { it.isNotBlank() }?.let { "le $it" }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgColor
                    )
                }
                if (result.summary.isNotBlank()) {
                    Text(
                        text = result.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = fgColor
                    )
                }
                Text(
                    text = "$selectedCount action(s) sélectionnée(s) pour mise à jour",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fgColor
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrescriptionProposalCard(
    proposal: PrescriptionProposal,
    alerts: List<Pair<VigilanceAlertEntity, MatchLevel>>,
    onUpdateProposal: (PrescriptionProposal) -> Unit,
    onOpenVigilanceAlert: (String) -> Unit
) {
    var expanded by remember(proposal.id) { mutableStateOf(false) }
    val item = proposal.item

    val (badgeContainer, badgeContent, badgeIcon) = when (proposal.action) {
        PrescriptionAction.ADD_NEW -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.AddCircleOutline
        )
        PrescriptionAction.UPDATE_EXISTING -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.Update
        )
        PrescriptionAction.UNCHANGED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.CheckCircle
        )
        PrescriptionAction.SUGGEST_ARCHIVE -> Triple(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.RemoveCircleOutline
        )
    }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rx_proposal_card_${proposal.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = proposal.selected,
                    onCheckedChange = { checked ->
                        onUpdateProposal(proposal.copy(selected = checked))
                    },
                    modifier = Modifier.testTag("rx_proposal_checkbox_${proposal.id}")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = listOf(item.name, item.dosage).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.form} • Prises : ${item.timesOfDay}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (proposal.action != PrescriptionAction.SUGGEST_ARCHIVE) {
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.testTag("rx_proposal_expand_${proposal.id}")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.Edit,
                            contentDescription = if (expanded) "Réduire l'édition" else "Modifier ce médicament"
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeContainer,
                    border = BorderStroke(1.dp, badgeContent.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(badgeIcon, contentDescription = null, tint = badgeContent, modifier = Modifier.size(14.dp))
                        Text(
                            text = proposal.action.labelFr,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeContent
                        )
                    }
                }

                if (item.durationDays > 0 && proposal.action != PrescriptionAction.SUGGEST_ARCHIVE) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${item.durationDays} jour(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (item.renewalNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = item.renewalNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (proposal.diffLines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    proposal.diffLines.forEach { diff ->
                        Text(
                            text = "• $diff",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (proposal.action == PrescriptionAction.UPDATE_EXISTING) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            if (item.instructions.isNotBlank() && proposal.action != PrescriptionAction.SUGGEST_ARCHIVE) {
                Text(
                    text = item.instructions,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (proposal.action == PrescriptionAction.UPDATE_EXISTING || proposal.action == PrescriptionAction.UNCHANGED) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onUpdateProposal(proposal.copy(addStockToExisting = !proposal.addStockToExisting))
                        }
                ) {
                    Checkbox(
                        checked = proposal.addStockToExisting,
                        onCheckedChange = { checked ->
                            onUpdateProposal(proposal.copy(addStockToExisting = checked))
                        }
                    )
                    Text(
                        text = "Ajouter +${item.stockQuantity} au stock actuel (${proposal.matchedMedication?.stockQuantity ?: 0})",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (alerts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MediSnap Vigilance (${alerts.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        alerts.take(2).forEach { (alert, level) ->
                            TextButton(
                                onClick = { onOpenVigilanceAlert(alert.alertId) },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = "• [${alert.priorityEnum.labelFr}] ${alert.title} (${level.labelFr})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded && proposal.action != PrescriptionAction.SUGGEST_ARCHIVE) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    HorizontalDivider()
                    OutlinedTextField(
                        value = item.name,
                        onValueChange = { onUpdateProposal(proposal.copy(item = item.copy(name = it))) },
                        label = { Text("Nom du médicament") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = item.dosage,
                            onValueChange = { onUpdateProposal(proposal.copy(item = item.copy(dosage = it))) },
                            label = { Text("Dosage") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = item.stockQuantity.toString(),
                            onValueChange = {
                                val parsed = it.toIntOrNull()?.coerceAtLeast(1) ?: item.stockQuantity
                                onUpdateProposal(proposal.copy(item = item.copy(stockQuantity = parsed)))
                            },
                            label = { Text("Stock") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.7f),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Text(
                        text = "Horaires rapides :",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val currentSlots = remember(item.timesOfDay) {
                        item.timesOfDay.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("08:00" to "Matin", "12:00" to "Midi", "16:00" to "16h", "20:00" to "Soir", "22:00" to "Coucher")
                            .forEach { (slot, label) ->
                                val isSlotSelected = slot in currentSlots
                                FilterChip(
                                    selected = isSlotSelected,
                                    onClick = {
                                        val updated = if (isSlotSelected) {
                                            (currentSlots - slot).ifEmpty { setOf(slot) }
                                        } else {
                                            currentSlots + slot
                                        }
                                        val normalized = PrescriptionScannerService.normalizeTimesOfDay(updated.joinToString(","))
                                        onUpdateProposal(proposal.copy(item = item.copy(timesOfDay = normalized)))
                                    },
                                    label = { Text("$label $slot") }
                                )
                            }
                    }

                    OutlinedTextField(
                        value = item.timesOfDay,
                        onValueChange = { onUpdateProposal(proposal.copy(item = item.copy(timesOfDay = it))) },
                        label = { Text("Horaires (HH:MM séparés par virgule)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = item.instructions,
                        onValueChange = { onUpdateProposal(proposal.copy(item = item.copy(instructions = it))) },
                        label = { Text("Posologie / consignes") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrescriptionApplyConfirmDialog(
    addCount: Int,
    updateCount: Int,
    archiveCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Update, contentDescription = null) },
        title = { Text("Appliquer cette ordonnance ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Les changements suivants seront appliqués à votre traitement et à votre programme du jour :")
                if (addCount > 0) Text("• $addCount nouveau(x) médicament(s) ajouté(s)")
                if (updateCount > 0) Text("• $updateCount traitement(s) existant(s) mis à jour")
                if (archiveCount > 0) Text("• $archiveCount traitement(s) archivé(s) (historique conservé)")
                Text(
                    text = "Les prises déjà marquées comme prises ou passées ne seront pas effacées.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("rx_confirm_apply_button")
            ) {
                Text("Confirmer la mise à jour")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}
