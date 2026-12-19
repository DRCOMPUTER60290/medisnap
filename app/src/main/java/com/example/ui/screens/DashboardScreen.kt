package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import com.example.R
import com.example.data.model.Medication
import com.example.data.model.MedicationLog
import com.example.ui.components.AdherenceDonut
import com.example.ui.theme.PremiumBlueGradient
import com.example.ui.theme.PremiumTealGradient

import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.ui.PersonalMedicationVigilanceBadge
import com.example.vigilance.ui.VigilanceDashboardSummary
import com.example.vigilance.ui.effectivePriorityForMatch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    medications: List<Medication>,
    todayLogs: List<MedicationLog>,
    isBiometricLockEnabled: Boolean = true,
    vigilanceSummary: VigilanceDashboardSummary? = null,
    onMarkTaken: (MedicationLog) -> Unit,
    onMarkSkipped: (MedicationLog) -> Unit,
    onNavigateToAdd: () -> Unit,
    onNavigateToSync: () -> Unit,
    onNavigateToVigilance: () -> Unit = {},
    onNavigateToAdherence: () -> Unit = {},
    onLockApp: () -> Unit = {},
    vigilanceAlerts: List<VigilanceAlertEntity> = emptyList(),
    vigilanceMatches: List<VigilanceAlertMatchEntity> = emptyList(),
    lastSyncError: String = "",
    onOpenVigilanceAlert: (String) -> Unit = {},
    onNavigateToConcernedMeds: () -> Unit = onNavigateToVigilance
) {
    val totalLogs = todayLogs.size
    val takenLogs = todayLogs.count { it.status == "TAKEN" }
    val adherencePercent = if (totalLogs > 0) takenLogs.toFloat() / totalLogs else 1.0f
    val pendingLogs = todayLogs.filter { it.status == "PENDING" }
    val nextPending = pendingLogs.minByOrNull { it.scheduledTimeMs }
    val lowStockMeds = medications.filter { it.stockQuantity <= it.lowStockThreshold }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MediSnap 🩺",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Suivi & Rappels Intelligents",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isBiometricLockEnabled) {
                        Surface(
                            onClick = onLockApp,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("lock_app_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Verrouiller l’application",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onNavigateToSync,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dashboard_security_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = "Sauvegarde et Sécurité RGPD",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                onClick = onNavigateToAdherence,
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Observance Quotidienne",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$takenLogs sur $totalLogs doses prises aujourd'hui",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "RGPD • Biométrie • AES-256",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    AdherenceDonut(
                        percentage = adherencePercent,
                        streakDays = 7
                    )
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_medisnap_hero_1786604669642),
                    contentDescription = "MediSnap Banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                            )
                        )
                        .padding(18.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(
                        text = "Prenez soin de votre santé en toute sérénité",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (vigilanceSummary != null) {
            item {
                val hasCritical = vigilanceSummary.criticalMatchedCount > 0
                val hasMatched = vigilanceSummary.matchedAlertsCount > 0
                val cardBg = when {
                    hasCritical -> MaterialTheme.colorScheme.errorContainer
                    hasMatched -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val cardContent = when {
                    hasCritical -> MaterialTheme.colorScheme.onErrorContainer
                    hasMatched -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Card(
                    onClick = onNavigateToVigilance,
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (hasCritical) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(22.dp)
                        )
                        .testTag("dashboard_vigilance_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    imageVector = if (hasMatched) Icons.Default.Warning else Icons.Default.Shield,
                                    contentDescription = "MediSnap Vigilance",
                                    tint = if (hasCritical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "MediSnap Vigilance",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cardContent
                                    )
                                    Text(
                                        text = when {
                                            hasCritical -> "${vigilanceSummary.criticalMatchedCount} alerte(s) critique(s) sur vos traitements (${vigilanceSummary.unreadAlertsCount} non lue(s))"
                                            hasMatched -> "${vigilanceSummary.matchedAlertsCount} alerte(s) à consulter pour vos traitements"
                                            else -> "Aucune alerte identifiée lors de la dernière vérification"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cardContent.copy(alpha = 0.9f)
                                    )
                                }
                            }
                            TextButton(onClick = onNavigateToVigilance) {
                                Text("Ouvrir")
                            }
                        }

                        if (hasMatched || vigilanceSummary.unreadAlertsCount > 0 || vigilanceSummary.matchedMedicationsCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${vigilanceSummary.confirmedMedicationsCount} confirmé(s) • ${vigilanceSummary.possibleMedicationsCount} à vérifier • ${vigilanceSummary.unreadAlertsCount} non lue(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cardContent.copy(alpha = 0.85f),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onNavigateToConcernedMeds,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dashboard_concerned_meds_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Mes médicaments concernés")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (nextPending != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Prochaine prise à ${nextPending.timeSlot}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "${nextPending.medicationName} — ${nextPending.dosage}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        val medDetail = medications.find { it.id == nextPending.medicationId }
                        if (!medDetail?.instructions.isNullOrBlank()) {
                            Text(
                                text = "💡 ${medDetail?.instructions}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onMarkTaken(nextPending) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pris")
                            }

                            OutlinedButton(
                                onClick = { onMarkSkipped(nextPending) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Passer")
                            }
                        }
                    }
                }
            }
        }

        if (lowStockMeds.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Alerte Réapprovisionnement Stock",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "${lowStockMeds.joinToString { "${it.name} (${it.stockQuantity} restants)" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Programme du jour",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (todayLogs.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Aucune prise programmée pour aujourd'hui.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(todayLogs) { log ->
                val medInfo = medications.find { it.id == log.medicationId }
                val colorHex = medInfo?.colorHex ?: "#0F62FE"
                val tagColor = try { Color(android.graphics.Color.parseColor(colorHex)) } catch (e: Exception) { MaterialTheme.colorScheme.primary }
                val alertsById = vigilanceAlerts.associateBy { it.alertId }
                val pairedAlerts = vigilanceMatches
                    .filter {
                        it.medicationId == log.medicationId &&
                            (it.levelEnum == MatchLevel.CONFIRMED_MATCH ||
                                it.levelEnum == MatchLevel.POSSIBLE_MATCH ||
                                it.levelEnum == MatchLevel.INSUFFICIENT_DATA)
                    }
                    .mapNotNull { match -> alertsById[match.alertId]?.let { alert -> alert to match } }
                    .sortedWith(
                        compareByDescending<Pair<VigilanceAlertEntity, VigilanceAlertMatchEntity>> { it.second.levelEnum.rank }
                            .thenBy { effectivePriorityForMatch(it.first.priorityEnum, it.second.levelEnum).sortOrder }
                    )
                val topPair = pairedAlerts.firstOrNull()
                val hasMedIdentifiers = medInfo != null && (
                    medInfo.cisCode.isNotBlank() ||
                        medInfo.cip13Code.isNotBlank() ||
                        medInfo.activeIngredient.isNotBlank()
                    )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(tagColor)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${log.medicationName} (${log.dosage})",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (!medInfo?.instructions.isNullOrBlank()) {
                                        "Heure : ${log.timeSlot} • ${medInfo?.instructions}"
                                    } else {
                                        "Heure : ${log.timeSlot}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (topPair != null || hasMedIdentifiers || (vigilanceSummary?.lastSyncAtMs ?: 0L) > 0L) {
                                    PersonalMedicationVigilanceBadge(
                                        topAlert = topPair?.first,
                                        topMatch = topPair?.second,
                                        totalAlertsForMed = pairedAlerts.size,
                                        lastSyncAtMs = vigilanceSummary?.lastSyncAtMs ?: 0L,
                                        lastSyncError = lastSyncError,
                                        hasIdentifiers = hasMedIdentifiers,
                                        onClickAlert = onOpenVigilanceAlert,
                                        tagPrefix = "dashboard_med_vigilance"
                                    )
                                }
                            }
                        }

                        when (log.status) {
                            "TAKEN" -> {
                                SuggestionChip(
                                    onClick = {},
                                    label = { Text("Pris ✅", fontWeight = FontWeight.Bold) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        labelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                            "SKIPPED" -> {
                                SuggestionChip(
                                    onClick = {},
                                    label = { Text("Ignoré ⏭️") },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            else -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(onClick = { onMarkTaken(log) }) {
                                        Icon(Icons.Default.Check, contentDescription = "Pris", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { onMarkSkipped(log) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Ignorer", tint = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

