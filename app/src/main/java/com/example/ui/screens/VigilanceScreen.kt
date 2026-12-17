package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.data.model.Medication
import com.example.vigilance.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun VigilanceScreen(medications: List<Medication>, onBack: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val store = remember(context) { VigilanceStore(context) }
    val coroutineScope = rememberCoroutineScope()
    var feed by remember { mutableStateOf(store.cached()) }
    var enabled by remember { mutableStateOf(store.enabled) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var onlyMine by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    suspend fun refresh() {
        if (!store.configured || busy) return
        busy = true
        error = false
        try { feed = withContext(Dispatchers.IO) { store.refresh() } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = true }
        finally { busy = false }
    }

    LaunchedEffect(Unit) { refresh() }
    val publications = feed?.publications.orEmpty()
    val possible = publications.filter { item -> medications.any { VigilanceMatcher.possibleMention(it.name, item) } }
    val filtered = (if (onlyMine) possible else publications).filter {
        it.title.contains(query, ignoreCase = true) || it.source.contains(query, ignoreCase = true)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("Retour") }
            Text("MediSnap Vigilance", style = MaterialTheme.typography.headlineMedium)
            Text("Veille documentaire · France et Europe", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Surveillance", style = MaterialTheme.typography.titleMedium)
                    Text(if (store.centralized) "Collecte centralisée" else "Mode test : flux publics directs, sans compte Firebase de veille.")
                    feed?.sources?.forEach { (name, status) -> Text("$name : " + when (status) { "ok" -> "actualisé"; "archive" -> "archive historique"; else -> "indisponible" }, style = MaterialTheme.typography.bodySmall) }
                    Text(when {
                        !store.configured -> "Service central non configuré dans cette version."
                        error || feed?.sourceStatus == "error" -> "Collecte partielle ou indisponible : les informations précédentes peuvent être périmées."
                        feed == null || feed?.sourceStatus == "not_checked" -> "Aucune collecte réussie à ce jour."
                        System.currentTimeMillis() - (feed?.checkedAt ?: 0L) > 24 * 60 * 60 * 1000L -> "Les données peuvent être périmées."
                        else -> "Flux de publications disponible. La couverture n'est pas exhaustive."
                    })
                    feed?.let { Text("Dernière vérification du flux : " + DateFormat.getDateTimeInstance().format(Date(it.checkedAt))) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Veille en arrière-plan", Modifier.weight(1f))
                        Switch(enabled, onCheckedChange = {
                            enabled = it
                            store.enabled = it
                            VigilanceWorker.schedule(context, it)
                        }, enabled = store.configured)
                    }
                    OutlinedButton(onClick = { coroutineScope.launch { refresh() } }, enabled = store.configured && !busy) {
                        Text(if (busy) "Actualisation…" else "Actualiser")
                    }
                    Text("Correspondances possibles : ${possible.size}. La veille ne garantit pas l'absence de risque.")
                }
            }
        }
        item {
            Text("Sources de référence", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { uriHandler.openUri("https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf") }) { Text("Prescrire — bilan 2026 (archive)") }
            TextButton(onClick = { uriHandler.openUri("https://base-donnees-publique.medicaments.gouv.fr/") }) { Text("BDPM — rechercher une spécialité officielle") }
            TextButton(onClick = { uriHandler.openUri("https://ansm.sante.fr/") }) { Text("ANSM — informations officielles") }
            TextButton(onClick = { uriHandler.openUri("https://www.ema.europa.eu/en/news-events/rss-feeds") }) { Text("EMA — publications officielles") }
            Text("Un avis indépendant n'est pas une décision de retrait. Ne modifiez pas un traitement sans avis médical ou pharmaceutique.", style = MaterialTheme.typography.bodySmall)
        }
        item { BdpmReferencePanel() }
        item {
            OutlinedTextField(query, { query = it }, label = { Text("Rechercher une publication") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!onlyMine, { onlyMine = false }, label = { Text("Toutes") })
                FilterChip(onlyMine, { onlyMine = true }, label = { Text("Mes médicaments") })
            }
        }
        if (filtered.isEmpty()) item { Text("Aucune publication correspondante dans les données disponibles.") }
        items(filtered, key = { it.id }) { article ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(article.source + " · " + if (article.category == "INDEPENDENT_REVIEW") "Avis indépendant" else "Publication à consulter",
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Text(article.title, style = MaterialTheme.typography.titleMedium)
                    article.publishedAt?.let { Text(DateFormat.getDateInstance().format(Date(it)), style = MaterialTheme.typography.bodySmall) }
                    if (article in possible) Text("Mention possible — vérifiez la forme, le dosage et le périmètre avec votre pharmacien.")
                    if (article.scope.isNotBlank()) Text(article.scope)
                    TextButton(onClick = { uriHandler.openUri(article.url) }) { Text("Lire la source originale") }
                }
            }
        }
    }
}
