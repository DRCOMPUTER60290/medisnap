package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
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
fun VigilanceScreen(medications: List<Medication>, onBack: () -> Unit, initiallyMine: Boolean = false) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val store = remember(context) { VigilanceStore(context) }
    val catalog = remember(context) { PrescrireCatalog(context) }
    var catalogState by remember { mutableStateOf(catalog.current()) }
    var tab by remember { mutableStateOf(0) }
    var franceOnly by remember { mutableStateOf(!initiallyMine) }
    var catalogMine by remember { mutableStateOf(initiallyMine) }
    var catalogQuery by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    var feed by remember { mutableStateOf(store.cached()) }
    var enabled by remember { mutableStateOf(store.enabled) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var onlyMine by remember { mutableStateOf(initiallyMine) }
    var query by remember { mutableStateOf("") }

    suspend fun refresh() {
        if (!store.configured || busy) return
        busy = true
        error = false
        try {
            catalogState = withContext(Dispatchers.IO) { catalog.refresh() }
            feed = withContext(Dispatchers.IO) { store.refresh() }
        }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = true }
        finally { busy = false }
    }

    LaunchedEffect(Unit) { refresh() }
    val publications = feed?.publications.orEmpty().filter { it.source != "Prescrire" }
    val edition = catalogState.edition
    val catalogRows = remember(edition, catalogQuery, franceOnly, catalogMine, medications) {
        edition.entries.filter { (!franceOnly || it.france) && it.matches(catalogQuery) && (!catalogMine || medications.any { med -> it.possibleMention(med.name) }) }
    }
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
            TabRow(selectedTabIndex = tab) {
                listOf("Catalogue", "Actualités", "Sources").forEachIndexed { index, label ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
                }
            }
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
        if (tab == 0) {
            item {
                Text("Médicaments à écarter selon Prescrire", style = MaterialTheme.typography.titleLarge)
                Text("Bilan ${edition.year} · ${edition.franceCount} commercialisés en France sur ${edition.entries.size} entrées à la date du bilan.")
                Text("Avis indépendant, pas une interdiction officielle. Aucun niveau individuel de danger n'est calculé.")
                Text("Ne modifiez pas un traitement sans avis médical ou pharmaceutique.", style = MaterialTheme.typography.bodySmall)
                if (catalogState.checkedAt > 0) Text("Dernière vérification du catalogue : " + DateFormat.getDateTimeInstance().format(Date(catalogState.checkedAt)), style = MaterialTheme.typography.bodySmall)
                if (catalogState.status in listOf("error", "partial")) Text("Actualisation incomplète ; catalogue enregistré conservé.", color = MaterialTheme.colorScheme.error)
                if (catalogState.candidateYear > edition.year) Text("Un document ${catalogState.candidateYear} a été repéré : catalogue en attente de vérification avant publication.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { uriHandler.openUri(edition.sourceUrl) }) { Text("Lire le bilan original") }
                OutlinedTextField(catalogQuery, { catalogQuery = it }, label = { Text("Nom, substance ou famille") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(franceOnly, { franceOnly = !franceOnly }, label = { Text("France") })
                    FilterChip(!franceOnly, { franceOnly = false }, label = { Text("France + UE") })
                }
                FilterChip(catalogMine, { catalogMine = !catalogMine }, label = { Text("Mes médicaments · mentions possibles") })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFB91C1C))
                    Text("Effets graves documentés (sélection vérifiée)", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309))
                    Text("Avis défavorable ; gravité non cotée, pas nécessairement moindre", style = MaterialTheme.typography.bodySmall)
                }
                Text("${catalogRows.size} résultat(s) · pictogrammes illustratifs, pas des photos de boîtes", style = MaterialTheme.typography.labelMedium)
            }
            if (catalogRows.isEmpty()) item { Text("Aucun résultat dans cette édition.") }
            items(catalogRows, key = { "prescrire:" + it.name }) { entry ->
                PrescrireCatalogRow(entry, edition, medications.any { entry.possibleMention(it.name) },
                    publications.filter { article -> (listOf(entry.name) + entry.brands).any { VigilanceMatcher.possibleMention(it, article) } },
                    openUrl = { uriHandler.openUri(it) })
            }
        }
        if (tab == 2) {
        item {
            Text("Sources de référence", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { uriHandler.openUri("https://www.prescrire.org/portals/0/Pdf/Bilan/Pour_mieux-soigner_des_medicaments_a_ecarter__bilan_2026.pdf") }) { Text("Prescrire — bilan 2026 (archive)") }
            TextButton(onClick = { uriHandler.openUri("https://base-donnees-publique.medicaments.gouv.fr/") }) { Text("BDPM — rechercher une spécialité officielle") }
            TextButton(onClick = { uriHandler.openUri("https://ansm.sante.fr/") }) { Text("ANSM — informations officielles") }
            TextButton(onClick = { uriHandler.openUri("https://www.ema.europa.eu/en/news-events/rss-feeds") }) { Text("EMA — publications officielles") }
            Text("Un avis indépendant n'est pas une décision de retrait. Ne modifiez pas un traitement sans avis médical ou pharmaceutique.", style = MaterialTheme.typography.bodySmall)
        }
        item { BdpmReferencePanel() }
        }
        if (tab == 1) {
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
}

@Composable
private fun PrescrireCatalogRow(entry: PrescrireEntry, edition: PrescrireEdition, possible: Boolean,
    mentions: List<VigilancePublication>, openUrl: (String) -> Unit) {
    var expanded by remember(entry.name) { mutableStateOf(false) }
    val red = entry.severity == "serious_documented"
    val tone = if (red) Color(0xFFB91C1C) else Color(0xFFB45309)
    val symbol = when {
        entry.group.contains("Cardio") -> Icons.Default.Favorite
        entry.group.contains("Pneumo") -> Icons.Default.Air
        entry.group.contains("Neuro") || entry.group.contains("Psych") -> Icons.Default.Psychology
        entry.group.contains("Douleur") -> Icons.Default.Healing
        else -> Icons.Default.Medication
    }
    Card(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(symbol, contentDescription = "Illustration de la famille thérapeutique", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(entry.brands.firstOrNull() ?: entry.name, style = MaterialTheme.typography.titleMedium)
                if (entry.brands.isNotEmpty()) Text(entry.name, style = MaterialTheme.typography.bodyMedium)
                Text(entry.group, style = MaterialTheme.typography.bodySmall)
                if (entry.scope.isNotBlank()) Text(entry.scope, style = MaterialTheme.typography.bodySmall)
                if (possible) Text("Mention possible dans mes traitements", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                if (mentions.isNotEmpty()) Text("${mentions.size} publication(s) à consulter", style = MaterialTheme.typography.labelMedium)
                Text(if (red) "Effets graves documentés" else "Avis défavorable · gravité non cotée", color = tone, style = MaterialTheme.typography.labelMedium)
            }
            Icon(if (red) Icons.Default.Warning else Icons.Default.Info, contentDescription = if (red) "Effets graves documentés" else "Avis défavorable, gravité non cotée", tint = tone)
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry.brands.size > 1) Text("Noms cités : " + entry.brands.joinToString(", "))
                Text(if (entry.france) "Commercialisé en France à la date du bilan" else "Non commercialisé en France à la date du bilan")
                if (entry.reason.isNotBlank()) Text("Signal décrit dans le bilan : " + entry.reason)
                Text("Cet indicateur ne mesure ni la probabilité ni le risque individuel. Vérifier la présentation et la situation.")
                TextButton(onClick = { openUrl(edition.sourceUrl + "#page=" + entry.pages.first()) }) { Text("Lire Prescrire ${edition.year} · p. ${entry.pages.joinToString(", ")}") }
                mentions.take(5).forEach { article ->
                    TextButton(onClick = { openUrl(article.url) }) { Text(article.source + " : " + article.title) }
                }
            }
        }
    }
}
