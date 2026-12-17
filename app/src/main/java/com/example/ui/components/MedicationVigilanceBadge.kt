package com.example.ui.components

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.data.model.Medication
import com.example.vigilance.*

data class MedicationVigilanceSnapshot(
    val edition: PrescrireEdition?,
    val matches: Map<Int, MedicationVigilanceMatch>
)

/** React to the public cache updates while the user is on any treatment screen. */
@Composable
fun rememberMedicationVigilance(medications: List<Medication>): MedicationVigilanceSnapshot {
    val context = LocalContext.current.applicationContext
    val catalog = remember(context) { PrescrireCatalog(context) }
    val store = remember(context) { VigilanceStore(context) }
    var state by remember(context) { mutableStateOf(runCatching { catalog.current() }.getOrNull()) }
    var feed by remember(context) { mutableStateOf(store.cached()) }
    DisposableEffect(context) {
        val catalogPrefs = context.getSharedPreferences("prescrire_catalog", Context.MODE_PRIVATE)
        val feedPrefs = context.getSharedPreferences("vigilance_public_feed", Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (prefs == catalogPrefs && key == "catalog") state = runCatching { catalog.current() }.getOrNull()
            if (prefs == feedPrefs && key == "feed") feed = store.cached()
        }
        catalogPrefs.registerOnSharedPreferenceChangeListener(listener)
        feedPrefs.registerOnSharedPreferenceChangeListener(listener)
        state = runCatching { catalog.current() }.getOrNull()
        feed = store.cached()
        onDispose {
            catalogPrefs.unregisterOnSharedPreferenceChangeListener(listener)
            feedPrefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }
    return remember(medications, state, feed) {
        MedicationVigilanceSnapshot(state?.edition, MedicationVigilanceMatcher.match(medications, state?.edition, feed))
    }
}

@Composable
fun MedicationVigilanceBadge(match: MedicationVigilanceMatch, modifier: Modifier = Modifier) {
    var show by remember(match.medication.id) { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    // Colour is a description of a source, never a personal severity estimate.
    val red = match.hasPrescrire && match.severeDocumented && !match.hasScope
    val tone = if (red) Color(0xFFB91C1C) else Color(0xFFB45309)
    val label = when {
        match.hasPrescrire && match.hasScope -> "Prescrire : nom cité, forme/dose à vérifier"
        match.hasPrescrire -> "Prescrire : médicament cité"
        else -> "ANSM/EMA : mention possible"
    }
    Surface(onClick = { show = true }, modifier = modifier,
        color = tone.copy(alpha = 0.10f), shape = MaterialTheme.shapes.small) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(if (red) Icons.Default.Warning else Icons.Default.Info, contentDescription = null,
                tint = tone, modifier = Modifier.size(18.dp))
            Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("Vigilance · " + match.medication.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Traitement enregistré : " + match.medication.dosage + " · " + match.medication.form)
                    Text("Correspondance de nom uniquement. Vérifier la substance, la forme, le dosage et le contexte avec un professionnel de santé.")
                    match.entries.forEach { entry ->
                        val edition = match.edition
                        HorizontalDivider()
                        Text(entry.name, style = MaterialTheme.typography.titleSmall)
                        Text(if (entry.severity == "serious_documented") "Effets graves documentés dans le bilan" else "Avis défavorable ; gravité non cotée")
                        if (entry.scope.isNotBlank()) Text("Périmètre du bilan : " + entry.scope)
                        if (entry.reason.isNotBlank()) Text(entry.reason)
                        if (edition != null) TextButton(onClick = {
                            uriHandler.openUri(edition.sourceUrl + "#page=" + entry.pages.first())
                        }) { Text("Lire le bilan Prescrire " + edition.year) }
                    }
                    match.publications.take(5).forEach { article ->
                        HorizontalDivider()
                        Text("Mention possible · " + article.source)
                        TextButton(onClick = { uriHandler.openUri(article.url) }) { Text(article.title) }
                    }
                    Text("Ce signal ne signifie pas que votre traitement est contre-indiqué. Ne modifiez pas ou n'arrêtez pas votre traitement sans avis médical ou pharmaceutique.",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { show = false }) { Text("Fermer") } }
        )
    }
}
