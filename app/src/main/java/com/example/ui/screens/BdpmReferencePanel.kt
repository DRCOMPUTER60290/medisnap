package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.example.vigilance.BdpmReference
import com.example.vigilance.BdpmSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable
fun BdpmReferencePanel() {
    var snapshot by remember { mutableStateOf<BdpmSnapshot?>(null) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Référentiel officiel BDPM", style = MaterialTheme.typography.titleMedium)
            Text("Recherche locale par nom, substance, CIS ou CIP13. Aucun terme recherché n'est envoyé au serveur.")
            OutlinedButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; error = false
                    try { snapshot = withContext(Dispatchers.IO) { BdpmReference.download() } }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { error = true }
                    finally { busy = false }
                }
            }) { Text(if (busy) "Téléchargement…" else "Charger / actualiser la BDPM") }
            if (error) Text("Téléchargement impossible. Consultez le site officiel.", color = MaterialTheme.colorScheme.error)
            val data = snapshot
            if (data != null) {
                Text("Source : Base de données publique des médicaments. " + data.sourceDates, style = MaterialTheme.typography.bodySmall)
                Text("Téléchargée : " + DateFormat.getDateTimeInstance().format(Date(data.downloadedAt)))
                OutlinedTextField(query, { query = it }, label = { Text("Nom, substance, CIS ou CIP13") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val matches = remember(data, query) { BdpmReference.find(data.entries, query) }
                if (query.length >= 3 && matches.isEmpty()) Text("Aucun résultat dans les données chargées.")
                matches.take(10).forEach { med ->
                    HorizontalDivider()
                    Text(med.name, style = MaterialTheme.typography.titleSmall)
                    Text("CIS : " + med.cis + " · " + med.form + " · " + med.route)
                    if (med.codes.isNotEmpty()) Text("CIP13 : " + med.codes.joinToString(", "))
                    if (med.substances.isNotEmpty()) Text("Substances : " + med.substances.joinToString(", "))
                }
                if (matches.size > 10) Text("Affinez la recherche pour voir d'autres résultats.")
            }
            TextButton(onClick = { uriHandler.openUri("https://base-donnees-publique.medicaments.gouv.fr/telechargement") }) { Text("Source et dates officielles") }
        }
    }
}
