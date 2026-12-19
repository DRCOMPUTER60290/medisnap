package com.example.vigilance.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.VigilanceAvailabilityContainerDark
import com.example.ui.theme.VigilanceAvailabilityContainerLight
import com.example.ui.theme.VigilanceAvailabilityContentDark
import com.example.ui.theme.VigilanceAvailabilityContentLight
import com.example.ui.theme.VigilanceCriticalContainerDark
import com.example.ui.theme.VigilanceCriticalContainerLight
import com.example.ui.theme.VigilanceCriticalContentDark
import com.example.ui.theme.VigilanceCriticalContentLight
import com.example.ui.theme.VigilanceInfoContainerDark
import com.example.ui.theme.VigilanceInfoContainerLight
import com.example.ui.theme.VigilanceInfoContentDark
import com.example.ui.theme.VigilanceInfoContentLight
import com.example.ui.theme.VigilanceUnknownContainerDark
import com.example.ui.theme.VigilanceUnknownContainerLight
import com.example.ui.theme.VigilanceUnknownContentDark
import com.example.ui.theme.VigilanceUnknownContentLight
import com.example.ui.theme.VigilanceWarningContainerDark
import com.example.ui.theme.VigilanceWarningContainerLight
import com.example.ui.theme.VigilanceWarningContentDark
import com.example.ui.theme.VigilanceWarningContentLight
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceType
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun priorityContainerColor(priority: AlertPriority): Color {
    val dark = isSystemInDarkTheme()
    return when (priority) {
        AlertPriority.CRITICAL -> if (dark) VigilanceCriticalContainerDark else VigilanceCriticalContainerLight
        AlertPriority.WARNING -> if (dark) VigilanceWarningContainerDark else VigilanceWarningContainerLight
        AlertPriority.AVAILABILITY -> if (dark) VigilanceAvailabilityContainerDark else VigilanceAvailabilityContainerLight
        AlertPriority.INFORMATION -> if (dark) VigilanceInfoContainerDark else VigilanceInfoContainerLight
        AlertPriority.UNKNOWN -> if (dark) VigilanceUnknownContainerDark else VigilanceUnknownContainerLight
    }
}

@Composable
fun priorityContentColor(priority: AlertPriority): Color {
    val dark = isSystemInDarkTheme()
    return when (priority) {
        AlertPriority.CRITICAL -> if (dark) VigilanceCriticalContentDark else VigilanceCriticalContentLight
        AlertPriority.WARNING -> if (dark) VigilanceWarningContentDark else VigilanceWarningContentLight
        AlertPriority.AVAILABILITY -> if (dark) VigilanceAvailabilityContentDark else VigilanceAvailabilityContentLight
        AlertPriority.INFORMATION -> if (dark) VigilanceInfoContentDark else VigilanceInfoContentLight
        AlertPriority.UNKNOWN -> if (dark) VigilanceUnknownContentDark else VigilanceUnknownContentLight
    }
}

fun priorityIconFor(priority: AlertPriority): ImageVector = when (priority) {
    AlertPriority.CRITICAL -> Icons.Default.ErrorOutline
    AlertPriority.WARNING -> Icons.Default.Warning
    AlertPriority.AVAILABILITY -> Icons.Default.MedicalServices
    AlertPriority.INFORMATION -> Icons.Default.Info
    AlertPriority.UNKNOWN -> Icons.Default.HelpOutline
}

/**
 * Une correspondance incertaine doit afficher UNKNOWN ("À vérifier") même si l'alerte d'origine est rouge.
 */
fun effectivePriorityForMatch(alertPriority: AlertPriority, matchLevel: MatchLevel?): AlertPriority {
    return when (matchLevel) {
        MatchLevel.POSSIBLE_MATCH,
        MatchLevel.INSUFFICIENT_DATA -> AlertPriority.UNKNOWN
        else -> alertPriority
    }
}

fun priorityExplanationText(
    priority: AlertPriority,
    sourceName: String = "",
    regulatoryStatus: String = "",
    matchLevel: MatchLevel? = null
): String {
    val base = when (priority) {
        AlertPriority.CRITICAL -> "Mesure urgente ou alerte officielle prioritaire (rappel de lot, suspension d'AMM ou nouvelle contre-indication majeure) dont le périmètre est documenté."
        AlertPriority.WARNING -> "Information de sécurité importante ou évaluation scientifique indépendante défavorable (dont le bilan annuel Prescrire). Ne constitue pas à elle seule une interdiction réglementaire : parlez-en à votre médecin ou pharmacien."
        AlertPriority.AVAILABILITY -> "Information de tension d'approvisionnement ou de rupture de stock signalée par les autorités sanitaires."
        AlertPriority.INFORMATION -> "Information générale, documentaire ou recommandation de bon usage validée."
        AlertPriority.UNKNOWN -> "Correspondance possible ou information incomplète (numéro de lot, forme, voie ou dosage à confirmer). Cet indicateur ne signifie ni absence de risque ni alerte confirmée."
    }
    val provenance = buildString {
        if (sourceName.isNotBlank()) append("\nSource : $sourceName")
        if (regulatoryStatus == "INDEPENDENT_EVALUATION") {
            append(" (évaluation scientifique indépendante, distincte d'une décision ANSM/EMA)")
        } else if (regulatoryStatus == "OFFICIAL_DECISION") {
            append(" (décision réglementaire officielle)")
        }
        if (matchLevel == MatchLevel.POSSIBLE_MATCH) {
            append("\nStatut personnel : correspondance possible à vérifier sur votre boîte.")
        }
    }
    return "$base$provenance"
}

@Composable
fun PriorityBadge(
    priority: AlertPriority,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val icon = priorityIconFor(priority)
    val baseModifier = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = priorityContainerColor(priority),
        border = BorderStroke(1.dp, priorityContentColor(priority).copy(alpha = 0.25f)),
        modifier = baseModifier.semantics {
            contentDescription = "Priorité : ${priority.labelFr}"
        }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = priority.labelFr,
                tint = priorityContentColor(priority),
                modifier = Modifier.size(if (compact) 13.dp else 15.dp)
            )
            Text(
                text = priority.labelFr,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = priorityContentColor(priority),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PharmaceuticalFormThumbnail(
    forms: List<String>,
    routes: List<String>,
    contentDescriptionLabel: String,
    modifier: Modifier = Modifier
) {
    val joined = MedicationIdentifier.normalizeText((forms + routes).joinToString(" "))
    val (icon, formHint) = when {
        joined.contains("ophtalm") || joined.contains("collyre") -> Icons.Default.Visibility to "Collyre / ophtalmique"
        joined.contains("nasal") || joined.contains("inhal") || joined.contains("pulveris") || joined.contains("aerosol") ->
            Icons.Default.Air to "Inhalation / spray"
        joined.contains("inject") || joined.contains("perfusion") || joined.contains("seringue") || joined.contains("intraveine") ->
            Icons.Default.Vaccines to "Injectable / perfusion"
        joined.contains("gel") || joined.contains("creme") || joined.contains("pommade") || joined.contains("cutan") ->
            Icons.Default.WaterDrop to "Application cutanée"
        joined.contains("sirop") || joined.contains("buvable") || joined.contains("suspension") || joined.contains("sachet") ->
            Icons.Default.LocalDrink to "Forme liquide / sachet"
        else -> Icons.Default.Medication to "Forme pharmaceutique"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = "$formHint — $contentDescriptionLabel" }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = "$formHint pour $contentDescriptionLabel",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun PersonalMatchStatusChip(
    matchLevel: MatchLevel,
    modifier: Modifier = Modifier
) {
    val isConfirmed = matchLevel == MatchLevel.CONFIRMED_MATCH
    val label = if (isConfirmed) "Dans mes médicaments" else "Correspondance à vérifier"
    val bg = priorityContainerColor(if (isConfirmed) AlertPriority.WARNING else AlertPriority.UNKNOWN)
    val fg = priorityContentColor(if (isConfirmed) AlertPriority.WARNING else AlertPriority.UNKNOWN)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun PersonalMedicationVigilanceBadge(
    topAlert: VigilanceAlertEntity?,
    topMatch: VigilanceAlertMatchEntity?,
    totalAlertsForMed: Int,
    lastSyncAtMs: Long,
    lastSyncError: String,
    hasIdentifiers: Boolean,
    onClickAlert: (String) -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "med_vigilance"
) {
    if (topAlert != null && topMatch != null) {
        val effPriority = effectivePriorityForMatch(topAlert.priorityEnum, topMatch.levelEnum)
        val extraCount = (totalAlertsForMed - 1).coerceAtLeast(0)
        val message = when {
            topMatch.levelEnum == MatchLevel.POSSIBLE_MATCH || topMatch.levelEnum == MatchLevel.INSUFFICIENT_DATA ->
                "Correspondance possible — vérifier la forme ou le lot"
            topAlert.sourceType == VigilanceSourceType.PRESCRIRE.name ->
                "Figure dans le bilan Prescrire ${topAlert.prescrireYear.takeIf { it > 0 } ?: 2026}"
            else -> "Alerte officielle — consulter les détails"
        }
        val suffix = if (extraCount > 0) " (+$extraCount)" else ""
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = priorityContainerColor(effPriority),
            border = BorderStroke(1.dp, priorityContentColor(effPriority).copy(alpha = 0.3f)),
            modifier = modifier
                .minimumInteractiveComponentSize()
                .clickable { onClickAlert(topAlert.alertId) }
                .testTag("${tagPrefix}_badge_${topMatch.medicationId}")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = priorityIconFor(effPriority),
                    contentDescription = effPriority.labelFr,
                    tint = priorityContentColor(effPriority),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$message$suffix",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = priorityContentColor(effPriority),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else if (lastSyncError.isNotBlank() && lastSyncAtMs > 0L) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = priorityContainerColor(AlertPriority.UNKNOWN),
            modifier = modifier
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.HelpOutline,
                    contentDescription = "Données anciennes",
                    tint = priorityContentColor(AlertPriority.UNKNOWN),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Vérification indisponible — données du ${formatVigilanceShortDate(lastSyncAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = priorityContentColor(AlertPriority.UNKNOWN),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else if (hasIdentifiers || lastSyncAtMs > 0L) {
        // Ne jamais afficher d'indicateur vert signifiant "sans danger"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = modifier
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Information de vérification",
                tint = priorityContentColor(AlertPriority.INFORMATION),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (lastSyncAtMs > 0L) {
                    "Aucune alerte identifiée lors de la dernière vérification (${formatVigilanceShortDate(lastSyncAtMs)})"
                } else {
                    "Aucune alerte identifiée lors de la dernière vérification"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PriorityExplanationDialog(
    alert: VigilanceAlertEntity,
    matchLevel: MatchLevel? = null,
    onDismiss: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val effective = effectivePriorityForMatch(alert.priorityEnum, matchLevel)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = priorityIconFor(effective),
                contentDescription = effective.labelFr,
                tint = priorityContentColor(effective)
            )
        },
        title = { Text(effective.labelFr) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = priorityExplanationText(
                        priority = effective,
                        sourceName = alert.sourceName,
                        regulatoryStatus = alert.regulatoryStatus,
                        matchLevel = matchLevel
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "Catégorie : ${alert.categoryEnum.labelFr} • Périmètre : ${alert.geographicScope}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onOpenDetail) {
                Text("Consulter la fiche")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer")
            }
        }
    )
}

@Composable
fun CategoryPill(category: AlertCategory, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Text(
            text = category.labelFr,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun MatchLevelBanner(match: VigilanceAlertMatchEntity, modifier: Modifier = Modifier) {
    val isConfirmed = match.levelEnum == MatchLevel.CONFIRMED_MATCH
    val container = priorityContainerColor(if (isConfirmed) AlertPriority.CRITICAL else AlertPriority.UNKNOWN)
    val content = priorityContentColor(if (isConfirmed) AlertPriority.CRITICAL else AlertPriority.UNKNOWN)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, content.copy(alpha = 0.2f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isConfirmed) Icons.Default.Warning else Icons.Default.HelpOutline,
                contentDescription = match.levelEnum.labelFr,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "${match.medicationName} — ${match.levelEnum.labelFr}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = content
                )
                Text(
                    text = match.matchReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = content
                )
            }
        }
    }
}

@Composable
fun MedicalDisclaimerCard(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vigilance_medical_disclaimer")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Avertissement médical",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = BundledVigilanceData.MEDICAL_DISCLAIMER,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun GoogleVigilanceSyncCard(
    user: FirebaseUser?,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vigilance_google_sync_card")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (user != null) Icons.Default.CheckCircle else Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (user != null) {
                            "Sync cloud active (${user.email ?: "Compte Google"})"
                        } else {
                            "Catalogue hors-ligne actif — connectez Google pour le cloud"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (user != null) {
                            "Vos traitements restent 100 % sur cet appareil ; seules les alertes publiques sont synchronisées."
                        } else {
                            "Consultez le catalogue Prescrire 2026 hors ligne et activez Google uniquement si vous souhaitez la sync temps réel."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (user == null) {
                FilledTonalButton(
                    onClick = onSignInClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vigilance_google_signin_button")
                ) {
                    Text("Connecter")
                }
            } else {
                TextButton(
                    onClick = onSignOutClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("vigilance_google_signout_button")
                ) {
                    Text("Déconnecter")
                }
            }
        }
    }
}

fun formatVigilanceDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Jamais"
    val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE)
    return fmt.format(Date(timestampMs))
}

fun formatVigilanceShortDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Date inconnue"
    val fmt = SimpleDateFormat("dd MMM yyyy", Locale.FRANCE)
    return fmt.format(Date(timestampMs))
}
