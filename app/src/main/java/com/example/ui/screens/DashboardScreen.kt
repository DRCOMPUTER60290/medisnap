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
import com.example.ui.components.MedicationVigilanceBadge
import com.example.ui.components.rememberMedicationVigilance
import com.example.ui.theme.PremiumBlueGradient
import com.example.ui.theme.PremiumTealGradient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    medications: List<Medication>,
    todayLogs: List<MedicationLog>,
    isBiometricLockEnabled: Boolean = true,
    onMarkTaken: (MedicationLog) -> Unit,
    onMarkSkipped: (MedicationLog) -> Unit,
    onNavigateToAdd: () -> Unit,
    onNavigateToSync: () -> Unit,
    onLockApp: () -> Unit = {},
    onNavigateToVigilance: (() -> Unit)? = null,
    onNavigateToMyVigilance: (() -> Unit)? = null
) {
    val vigilance = rememberMedicationVigilance(medications)
    val matched = vigilance.matches.values.toList()
    val prescrireCount = matched.count { it.hasPrescrire }
    val totalLogs = todayLogs.size
    val takenLogs = todayLogs.count { it.status == "TAKEN" }
    val adherencePercent = if (totalLogs > 0) takenLogs.toFloat() / totalLogs else 1.0f
    val pendingLogs = todayLogs.filter { it.status == "PENDING" }
    val nextPending = pendingLogs.minByOrNull { it.scheduledTimeMs }
    val lowStockMeds = medications.filter { it.stockQuantity <= it.lowStockThreshold }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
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
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = if (matched.isNotEmpty()) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (matched.isNotEmpty()) Icons.Default.Warning else Icons.Default.Shield, contentDescription = null)
                        Text("Vigilance de mes médicaments", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (matched.isNotEmpty()) {
                        Text("$prescrireCount traitement(s) avec un nom cité par Prescrire · ${matched.size} avec une mention dans les sources consultées.")
                        matched.take(4).forEach { match ->
                            Text(match.medication.name + " · " + match.medication.dosage, fontWeight = FontWeight.SemiBold)
                            MedicationVigilanceBadge(match)
                        }
                        if (matched.size > 4) Text("Retrouvez les autres mentions dans Mes médicaments.", style = MaterialTheme.typography.bodySmall)
                        Text("Ne modifiez pas un traitement sans avis médical ou pharmaceutique.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(if (vigilance.edition != null) "Aucune correspondance de nom trouvée dans le catalogue Prescrire ${vigilance.edition.year} et les publications enregistrées." else "Catalogue non disponible.", style = MaterialTheme.typography.bodyMedium)
                        Text("Cela ne garantit pas l'absence de risque.", style = MaterialTheme.typography.bodySmall)
                    }
                    val open = if (prescrireCount > 0) onNavigateToMyVigilance ?: onNavigateToVigilance else onNavigateToVigilance
                    if (open != null) TextButton(onClick = open) { Text(if (prescrireCount > 0) "Voir mes médicaments cités" else "Consulter la vigilance") }
                }
            }
        }

        item {
            Card(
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

        if (onNavigateToVigilance != null) {
            item {
                Card(onClick = onNavigateToVigilance, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("MediSnap Vigilance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Publications de sécurité et veille sur vos médicaments", style = MaterialTheme.typography.bodyMedium)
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

                        vigilance.matches[nextPending.medicationId]?.let { match ->
                            Spacer(Modifier.height(8.dp))
                            MedicationVigilanceBadge(match)
                        }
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
                            Column {
                                Text(
                                    text = "${log.medicationName} (${log.dosage})",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Heure : ${log.timeSlot} • ${medInfo?.instructions ?: ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                vigilance.matches[log.medicationId]?.let { match ->
                                    Spacer(Modifier.height(6.dp))
                                    MedicationVigilanceBadge(match)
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

