package com.example.vigilance.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.vigilance.data.VigilanceSettingsState
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VigilanceSettingsScreen(
    settings: VigilanceSettingsState,
    currentUser: FirebaseUser?,
    isAdmin: Boolean,
    isRefreshing: Boolean,
    onUpdateSettings: ((VigilanceSettingsState) -> VigilanceSettingsState) -> Unit,
    onSyncNow: () -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Paramètres Vigilance") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("vigilance_settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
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
                .testTag("vigilance_settings_screen"),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                GoogleVigilanceSyncCard(
                    user = currentUser,
                    onSignInClick = onSignInGoogle,
                    onSignOutClick = onSignOutGoogle
                )
            }

            item {
                SettingsGroupCard(title = "1. Veille automatique & fréquence") {
                    SettingToggleRow(
                        title = "Activer la veille automatique",
                        subtitle = "Surveille périodiquement les alertes pour vos médicaments sans transmettre vos traitements au cloud.",
                        checked = settings.globalWatchEnabled,
                        testTag = "setting_global_watch_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(globalWatchEnabled = v) } }
                    )

                    HorizontalDivider()

                    SettingToggleRow(
                        title = "Uniquement pour mes médicaments",
                        subtitle = "Masquer les alertes générales hors de vos traitements actifs dans la liste principale.",
                        checked = settings.onlyMyMedications,
                        testTag = "setting_only_my_meds_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(onlyMyMedications = v) } }
                    )

                    HorizontalDivider()

                    Text(
                        text = "Intervalle de vérification :",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 6, 12, 24).forEach { hours ->
                            FilterChip(
                                selected = settings.checkIntervalHours == hours,
                                onClick = { onUpdateSettings { it.copy(checkIntervalHours = hours) } },
                                label = { Text("${hours}h") },
                                modifier = Modifier.testTag("setting_interval_${hours}h")
                            )
                        }
                    }

                    Button(
                        onClick = onSyncNow,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setting_sync_now_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isRefreshing) "Synchronisation en cours..." else "Vérifier maintenant")
                    }
                }
            }

            item {
                SettingsGroupCard(title = "2. Notifications par catégorie") {
                    SettingToggleRow(
                        title = "Alertes critiques & rappels de lots",
                        subtitle = "Canal haute priorité : rappels officiels ANSM/EMA et retraits d'AMM.",
                        checked = settings.notifyCriticalRecalls,
                        testTag = "setting_notify_critical_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyCriticalRecalls = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Sécurité & contre-indications",
                        subtitle = "Mises à jour de posologie, grossesse et sécurité d'emploi.",
                        checked = settings.notifySafetyAlerts,
                        testTag = "setting_notify_safety_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifySafetyAlerts = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Médicaments à écarter (Prescrire)",
                        subtitle = "Notifications lors de l'identification d'un traitement au bilan Prescrire.",
                        checked = settings.notifyPrescrireAvoid,
                        testTag = "setting_notify_prescrire_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyPrescrireAvoid = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Ruptures & tensions d'approvisionnement",
                        subtitle = "Disponibilité des traitements en officine.",
                        checked = settings.notifySupplyShortages,
                        testTag = "setting_notify_shortages_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifySupplyShortages = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Actualités scientifiques & HAS",
                        subtitle = "Publications PubMed et recommandations HAS (digest silencieux).",
                        checked = settings.notifyScientificSignals,
                        testTag = "setting_notify_scientific_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(notifyScientificSignals = v) } }
                    )
                }
            }

            item {
                SettingsGroupCard(title = "3. Réseau, batterie & confidentialité") {
                    SettingToggleRow(
                        title = "Télécharger uniquement en Wi-Fi",
                        subtitle = "Évite la synchronisation automatique sur données mobiles.",
                        checked = settings.wifiOnlySync,
                        testTag = "setting_wifi_only_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(wifiOnlySync = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Respecter l'économiseur de batterie",
                        subtitle = "Reporte les vérifications de fond lorsque la batterie est faible.",
                        checked = settings.batterySaverRespect,
                        testTag = "setting_battery_saver_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(batterySaverRespect = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Masquer les noms sur l'écran verrouillé",
                        subtitle = "Affiche « Alerte sanitaire » au lieu du nom commercial du médicament.",
                        checked = settings.lockscreenPrivateNotifications,
                        testTag = "setting_lockscreen_privacy_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(lockscreenPrivateNotifications = v) } }
                    )
                    HorizontalDivider()
                    SettingToggleRow(
                        title = "Heures silencieuses",
                        subtitle = "Met en silence les alertes non critiques pendant la nuit (les rappels critiques restent autorisés).",
                        checked = settings.quietHoursEnabled,
                        testTag = "setting_quiet_hours_switch",
                        onCheckedChange = { v -> onUpdateSettings { it.copy(quietHoursEnabled = v) } }
                    )
                    if (settings.quietHoursEnabled) {
                        Text(
                            text = "Plage silencieuse actuelle : ${settings.quietHoursStart} → ${settings.quietHoursEnd}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("21:00" to "07:00", "22:00" to "07:30", "23:00" to "08:00").forEach { (start, end) ->
                                FilterChip(
                                    selected = settings.quietHoursStart == start && settings.quietHoursEnd == end,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(quietHoursStart = start, quietHoursEnd = end)
                                        }
                                    },
                                    label = { Text("$start-$end") }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "4. Administration & sources distantes") {
                    Text(
                        text = if (isAdmin) {
                            "Compte administrateur vérifié actif. Accédez à la file de validation humaine, aux sources et aux logs."
                        } else {
                            "Consultez l'état de santé des sources publiques ou connectez le compte administrateur autorisé."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onOpenAdminConsole,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_open_admin_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isAdmin) "Ouvrir la console Administrateur" else "État des sources & Supervision")
                    }
                }
            }

            item {
                MedicalDisclaimerCard()
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
