package com.example.vigilance.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Medication
import com.example.vigilance.data.BundledVigilanceData
import com.example.vigilance.data.CatalogSnapshotMetadata
import com.example.vigilance.data.VigilanceSettingsState
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.model.AlertCategory
import com.example.vigilance.model.AlertPriority
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import com.example.vigilance.model.VigilanceAlertMatchEntity
import com.example.vigilance.model.VigilanceSourceType
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VigilanceScreen(
    summary: VigilanceDashboardSummary,
    alerts: List<VigilanceAlertEntity>,
    allAlerts: List<VigilanceAlertEntity>,
    matches: List<VigilanceAlertMatchEntity>,
    medications: List<Medication>,
    filters: VigilanceFilterState,
    settings: VigilanceSettingsState,
    currentUser: FirebaseUser?,
    isAdmin: Boolean,
    statusBanner: String?,
    onUpdateFilters: ((VigilanceFilterState) -> VigilanceFilterState) -> Unit,
    onClearFilters: () -> Unit,
    onRefresh: () -> Unit,
    onToggleAutoWatch: (Boolean) -> Unit,
    onSelectFamilyProfile: (String) -> Unit,
    onAlertClick: (String) -> Unit,
    onMarkAlertRead: (String) -> Unit,
    onDismissAlert: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onDismissBanner: () -> Unit,
    catalogMetadata: CatalogSnapshotMetadata = CatalogSnapshotMetadata()
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var showAdvancedFilters by remember { mutableStateOf(false) }
    var explainingAlert by remember { mutableStateOf<VigilanceAlertEntity?>(null) }

    val matchesByAlert = remember(matches) {
        matches.filter {
            it.levelEnum == MatchLevel.CONFIRMED_MATCH ||
                it.levelEnum == MatchLevel.POSSIBLE_MATCH ||
                it.levelEnum == MatchLevel.INSUFFICIENT_DATA
        }.groupBy { it.alertId }
    }

    val secondaryAlertCountById = remember(allAlerts) {
        val bySubstance = mutableMapOf<String, MutableSet<String>>()
        allAlerts.forEach { a ->
            val keys = (a.substanceIds + a.activeIngredients)
                .map { MedicationIdentifier.normalizeText(it) }
                .filter { it.isNotBlank() }
            keys.forEach { key ->
                bySubstance.getOrPut(key) { mutableSetOf() }.add(a.alertId)
            }
        }
        allAlerts.associate { a ->
            val keys = (a.substanceIds + a.activeIngredients)
                .map { MedicationIdentifier.normalizeText(it) }
                .filter { it.isNotBlank() }
            val relatedIds = keys.flatMap { bySubstance[it].orEmpty() }.toSet()
            a.alertId to (relatedIds - a.alertId).size
        }
    }

    val familyProfiles = remember(medications) {
        (listOf("Tous", "Moi") + medications.map { it.familyProfileName }.filter { it.isNotBlank() }).distinct()
    }

    val distinctSubstances = remember(allAlerts) {
        allAlerts.flatMap { it.activeIngredients }.distinct().sorted().take(12)
    }

    val prescrireDomains = remember(allAlerts) {
        allAlerts.filter { it.categoryEnum == AlertCategory.DRUG_AVOID || it.sourceType == VigilanceSourceType.PRESCRIRE.name }
            .mapNotNull { it.therapeuticDomain.takeIf { d -> d.isNotBlank() } }
            .distinct()
            .sorted()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("vigilance_screen"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MediSnap Vigilance",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Veille ANSM • Prescrire • BDPM • EMA • HAS",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isAdmin) {
                        IconButton(
                            onClick = onOpenAdmin,
                            modifier = Modifier.testTag("vigilance_admin_button")
                        ) {
                            Icon(
                                Icons.Default.AdminPanelSettings,
                                contentDescription = "Console administrateur Vigilance",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("vigilance_settings_button")
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Paramètres MediSnap Vigilance",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (!statusBanner.isNullOrBlank()) {
            item(key = "status_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vigilance_feedback_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Fermer le message",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "status_summary") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                    .testTag("vigilance_status_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (summary.autoWatchEnabled) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.outline
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (summary.autoWatchEnabled) "Veille automatique active" else "Veille automatique en pause",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Dernière synchro : ${formatVigilanceDate(summary.lastSyncAtMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = summary.autoWatchEnabled,
                            onCheckedChange = onToggleAutoWatch,
                            modifier = Modifier.testTag("vigilance_autowatch_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatBadge(
                            label = "Traitements",
                            value = "${summary.trackedMedsCount}",
                            modifier = Modifier.weight(1f)
                        )
                        StatBadge(
                            label = "Non lues",
                            value = "${summary.unreadAlertsCount}",
                            highlightError = summary.unreadAlertsCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                        StatBadge(
                            label = "Critiques",
                            value = "${summary.criticalMatchedCount}",
                            highlightError = summary.criticalMatchedCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (summary.unavailableSourcesCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${summary.unavailableSourcesCount} source(s) distante(s) momentanément dégradée(s) — cache local consultable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRefresh,
                            enabled = !summary.isRefreshing,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("vigilance_refresh_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (summary.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Actualisation...")
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Actualiser la veille")
                            }
                        }

                        if (!isAdmin) {
                            OutlinedButton(
                                onClick = onOpenAdmin,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("vigilance_sources_status_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sources")
                            }
                        }
                    }
                }
            }
        }

        item(key = "google_sync") {
            GoogleVigilanceSyncCard(
                user = currentUser,
                onSignInClick = onSignInGoogle,
                onSignOutClick = onSignOutGoogle
            )
        }

        item(key = "tabs_and_search") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ScrollableTabRow(
                    selectedTabIndex = VigilanceTab.entries.indexOf(filters.selectedTab),
                    edgePadding = 0.dp,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    VigilanceTab.entries.forEach { tab ->
                        Tab(
                            selected = filters.selectedTab == tab,
                            onClick = { onUpdateFilters { it.copy(selectedTab = tab) } },
                            text = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (filters.selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier.testTag("vigilance_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                if (familyProfiles.size > 2) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(familyProfiles) { profile ->
                            FilterChip(
                                selected = settings.activeFamilyProfileFilter.equals(profile, ignoreCase = true),
                                onClick = { onSelectFamilyProfile(profile) },
                                label = { Text("Profil : $profile") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = filters.searchQuery,
                        onValueChange = { q -> onUpdateFilters { it.copy(searchQuery = q) } },
                        placeholder = { Text("Médicament, substance, CIS, CIP13...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filters.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilters { it.copy(searchQuery = "") } }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Effacer la recherche")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vigilance_search_input")
                    )

                    FilledTonalIconButton(
                        onClick = { showAdvancedFilters = !showAdvancedFilters },
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("vigilance_filter_toggle_button")
                    ) {
                        Icon(
                            Icons.Default.FilterList,
                            contentDescription = "Filtres avancés"
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = filters.confirmedMedsOnly,
                            onClick = {
                                onUpdateFilters {
                                    it.copy(
                                        confirmedMedsOnly = !it.confirmedMedsOnly,
                                        possibleMedsOnly = if (!it.confirmedMedsOnly) false else it.possibleMedsOnly
                                    )
                                }
                            },
                            label = { Text("Dans mes médicaments") },
                            modifier = Modifier.testTag("filter_confirmed_meds")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filters.possibleMedsOnly,
                            onClick = {
                                onUpdateFilters {
                                    it.copy(
                                        possibleMedsOnly = !it.possibleMedsOnly,
                                        confirmedMedsOnly = if (!it.possibleMedsOnly) false else it.confirmedMedsOnly
                                    )
                                }
                            },
                            label = { Text("Correspondance à vérifier") },
                            modifier = Modifier.testTag("filter_possible_meds")
                        )
                    }
                    item {
                        FilterChip(
                            selected = filters.includeWithdrawnHistory,
                            onClick = {
                                onUpdateFilters { it.copy(includeWithdrawnHistory = !it.includeWithdrawnHistory) }
                            },
                            label = { Text("Historique retraits (${catalogMetadata.withdrawnHistoryCount})") },
                            modifier = Modifier.testTag("filter_withdrawn_history")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vigilance_catalog_coverage_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bilan Prescrire ${catalogMetadata.editionYear} • ${catalogMetadata.expectedFranceCount} en France / ${catalogMetadata.expectedTotalEuCount} UE (v${catalogMetadata.snapshotVersion})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${alerts.size} fiche(s) affichée(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedVisibility(visible = showAdvancedFilters) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vigilance_filters_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Filtres détaillés (8 critères)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = onClearFilters) {
                                    Text("Réinitialiser")
                                }
                            }

                            // 1 & 2. Non lues / Mes traitements
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = filters.unreadOnly,
                                    onClick = { onUpdateFilters { it.copy(unreadOnly = !it.unreadOnly) } },
                                    label = { Text("Non lues") },
                                    modifier = Modifier.testTag("filter_unread_only")
                                )
                                FilterChip(
                                    selected = filters.matchedOnly,
                                    onClick = { onUpdateFilters { it.copy(matchedOnly = !it.matchedOnly) } },
                                    label = { Text("Mes traitements uniquement") },
                                    modifier = Modifier.testTag("filter_matched_only")
                                )
                            }

                            // 3. Priorité
                            Text("Priorité :", style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AlertPriority.entries) { prio ->
                                    FilterChip(
                                        selected = filters.selectedPriority == prio,
                                        onClick = {
                                            onUpdateFilters {
                                                it.copy(selectedPriority = if (it.selectedPriority == prio) null else prio)
                                            }
                                        },
                                        label = { Text(prio.labelFr) }
                                    )
                                }
                            }

                            // 4. Catégorie
                            Text("Catégorie :", style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(AlertCategory.entries) { cat ->
                                    FilterChip(
                                        selected = filters.selectedCategory == cat,
                                        onClick = {
                                            onUpdateFilters {
                                                it.copy(selectedCategory = if (it.selectedCategory == cat) null else cat)
                                            }
                                        },
                                        label = { Text(cat.labelFr) }
                                    )
                                }
                            }

                            // 5. Source
                            Text("Source officielle / scientifique :", style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(VigilanceSourceType.entries) { src ->
                                    FilterChip(
                                        selected = filters.selectedSourceType == src,
                                        onClick = {
                                            onUpdateFilters {
                                                it.copy(selectedSourceType = if (it.selectedSourceType == src) null else src)
                                            }
                                        },
                                        label = { Text(src.displayLabel) }
                                    )
                                }
                            }

                            // 6. Période / Plage de dates
                            Text("Période :", style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(7 to "7 jours", 30 to "30 jours", 365 to "1 an")) { (days, label) ->
                                    FilterChip(
                                        selected = filters.maxAgeDays == days,
                                        onClick = {
                                            onUpdateFilters {
                                                it.copy(maxAgeDays = if (it.maxAgeDays == days) null else days)
                                            }
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            // 7. Par médicament personnel
                            if (medications.isNotEmpty()) {
                                Text("Médicament suivi :", style = MaterialTheme.typography.labelSmall)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(medications) { med ->
                                        FilterChip(
                                            selected = filters.selectedMedicationId == med.id,
                                            onClick = {
                                                onUpdateFilters {
                                                    it.copy(selectedMedicationId = if (it.selectedMedicationId == med.id) null else med.id)
                                                }
                                            },
                                            label = { Text(med.name) }
                                        )
                                    }
                                }
                            }

                            // 8. Par substance (DCI)
                            if (distinctSubstances.isNotEmpty()) {
                                Text("Substance / DCI :", style = MaterialTheme.typography.labelSmall)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(distinctSubstances) { dci ->
                                        FilterChip(
                                            selected = filters.selectedSubstance == dci,
                                            onClick = {
                                                onUpdateFilters {
                                                    it.copy(selectedSubstance = if (it.selectedSubstance == dci) null else dci)
                                                }
                                            },
                                            label = { Text(dci) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dedicated Prescrire "Médicaments à écarter" clinical context header
        if (filters.selectedTab == VigilanceTab.PRESCRIRE_AVOID) {
            item(key = "prescrire_header") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prescrire_section_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Revue Prescrire — Médicaments à écarter (Bilan 2026)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Évaluation scientifique indépendante distincte des décisions réglementaires ANSM/EMA. Comparez avec vos traitements sans jamais arrêter de médicament sans avis médical.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (prescrireDomains.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = filters.prescrireDomain == null,
                                        onClick = { onUpdateFilters { it.copy(prescrireDomain = null) } },
                                        label = { Text("Tous domaines") }
                                    )
                                }
                                items(prescrireDomains) { domain ->
                                    FilterChip(
                                        selected = filters.prescrireDomain == domain,
                                        onClick = {
                                            onUpdateFilters {
                                                it.copy(prescrireDomain = if (it.prescrireDomain == domain) null else domain)
                                            }
                                        },
                                        label = { Text(domain) }
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    uriHandler.openUri(BundledVigilanceData.PRESCRIRE_BILAN_2026_URL)
                                }.onFailure {
                                    Toast.makeText(context, "Impossible d'ouvrir le PDF Prescrire.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Consulter le bilan officiel 2026 (PDF)")
                        }
                    }
                }
            }
        }

        if (alerts.isEmpty()) {
            item(key = "empty_alerts") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vigilance_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (filters.selectedTab == VigilanceTab.MY_ALERTS) {
                                "Aucune alerte identifiée lors de la dernière vérification"
                            } else {
                                "Aucune alerte ne correspond aux critères sélectionnés."
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Ce résultat reflète uniquement les sources connues et les codes saisis dans l'application, sans garantir l'absence de risque.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (filters.selectedTab == VigilanceTab.MY_ALERTS) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateFilters { it.copy(selectedTab = VigilanceTab.ALL_ALERTS) }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("vigilance_explore_catalog_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Explorer le catalogue complet")
                            }
                        }
                    }
                }
            }
        } else {
            items(alerts, key = { it.alertId }) { alert ->
                val alertMatches = matchesByAlert[alert.alertId].orEmpty()
                VigilanceAlertCard(
                    alert = alert,
                    matches = alertMatches,
                    secondaryAlertCount = secondaryAlertCountById[alert.alertId] ?: 0,
                    onClick = { onAlertClick(alert.alertId) },
                    onExplainPriority = { explainingAlert = alert },
                    onMarkRead = { onMarkAlertRead(alert.alertId) },
                    onDismiss = { onDismissAlert(alert.alertId) }
                )
            }
        }

        item(key = "disclaimer_footer") {
            MedicalDisclaimerCard()
        }
    }

    explainingAlert?.let { target ->
        val topMatchLevel = matchesByAlert[target.alertId]
            ?.maxByOrNull { it.levelEnum.rank }
            ?.levelEnum
        PriorityExplanationDialog(
            alert = target,
            matchLevel = topMatchLevel,
            onDismiss = { explainingAlert = null },
            onOpenDetail = {
                explainingAlert = null
                onAlertClick(target.alertId)
            }
        )
    }
}

@Composable
private fun StatBadge(
    label: String,
    value: String,
    highlightError: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlightError) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (highlightError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (highlightError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VigilanceAlertCard(
    alert: VigilanceAlertEntity,
    matches: List<VigilanceAlertMatchEntity>,
    secondaryAlertCount: Int,
    onClick: () -> Unit,
    onExplainPriority: () -> Unit,
    onMarkRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val topMatch = matches.maxByOrNull { it.levelEnum.rank }
    val displayPriority = effectivePriorityForMatch(alert.priorityEnum, topMatch?.levelEnum)
    val dciLabel = alert.activeIngredients.joinToString(", ").ifBlank { alert.title }
    val commercialLabel = alert.medicationNames.joinToString(", ")

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("vigilance_alert_card_${alert.alertId}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                PharmaceuticalFormThumbnail(
                    forms = alert.pharmaceuticalForms,
                    routes = alert.administrationRoutes,
                    contentDescriptionLabel = commercialLabel.ifBlank { dciLabel }
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!alert.isRead) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            text = alert.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (alert.isRead) FontWeight.SemiBold else FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (commercialLabel.isNotBlank() && !commercialLabel.equals(alert.title, ignoreCase = true)) {
                        Text(
                            text = "Spécialité(s) : $commercialLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val scopeDetails = listOfNotNull(
                        alert.sourceName.takeIf { it.isNotBlank() },
                        alert.prescrireYear.takeIf { it > 0 }?.toString(),
                        alert.geographicScope.takeIf { it.isNotBlank() },
                        alert.therapeuticDomain.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")

                    Text(
                        text = scopeDetails,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PriorityBadge(
                    priority = displayPriority,
                    compact = true,
                    onClick = onExplainPriority,
                    modifier = Modifier.testTag("alert_priority_badge_${alert.alertId}")
                )

                CategoryPill(category = alert.categoryEnum)

                if (topMatch != null) {
                    PersonalMatchStatusChip(matchLevel = topMatch.levelEnum)
                }

                if (!alert.isActive) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Retiré du bilan ${alert.prescrireYear.takeIf { it > 0 } ?: 2026}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (secondaryAlertCount > 0) {
                Text(
                    text = "+$secondaryAlertCount info(s) pour cette substance",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            matches.forEach { match ->
                MatchLevelBanner(match = match)
            }

            Text(
                text = alert.summary.substringBefore("\n\nInformation issue de sources").trim(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Publié le ${formatVigilanceShortDate(alert.sourcePublicationDate)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Consulter la fiche",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!alert.isRead) {
                        IconButton(
                            onClick = onMarkRead,
                            modifier = Modifier.testTag("alert_mark_read_${alert.alertId}")
                        ) {
                            Icon(
                                Icons.Default.DoneAll,
                                contentDescription = "Marquer comme lue",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("alert_dismiss_${alert.alertId}")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Masquer cette alerte",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
