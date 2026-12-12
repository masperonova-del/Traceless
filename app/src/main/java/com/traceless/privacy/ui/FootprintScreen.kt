package com.traceless.privacy.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.traceless.privacy.data.FootprintVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FootprintScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vault = remember { FootprintVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<FootprintVault.Record>>(emptyList()) }
    var platform by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("Publication") }
    var url by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(FootprintVault.STATUSES.first()) }
    var statusMenu by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<FootprintVault.Record?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    suspend fun refresh() { records = withContext(Dispatchers.IO) { vault.list() } }

    LaunchedEffect(Unit) {
        runCatching { refresh() }.onFailure { error = it.message ?: "Impossible de lire le registre." }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("FOOTPRINT", style = MaterialTheme.typography.headlineMedium)
            Text("Registre local des contenus et profils que vous souhaitez vérifier ou faire retirer.",
                color = Color(0xFFA8B8CC))
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101F32)),
                shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ajouter une trace", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(platform, { platform = it }, label = { Text("Plateforme ou site") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(kind, { kind = it }, label = { Text("Type (publication, commentaire, profil…)") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Lien public (https://)") },
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Column {
                        Text("État de la démarche", color = Color(0xFFA8B8CC))
                        TextButton(onClick = { statusMenu = true }) { Text(status, color = Color(0xFF43E0CF)) }
                        DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                            FootprintVault.STATUSES.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = {
                                    status = option
                                    statusMenu = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(note, { note = it }, label = { Text("Note facultative") },
                        modifier = Modifier.fillMaxWidth(), minLines = 2)
                    if (error != null) Text(error ?: "", color = Color(0xFFFFB6B6))
                    Button(onClick = {
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { vault.save(platform, kind, url, status, note) }
                                platform = ""; kind = "Publication"; url = ""; note = ""
                                refresh()
                            } catch (e: Exception) {
                                error = e.message ?: "Enregistrement impossible."
                            } finally { saving = false }
                        }
                    }, enabled = !saving && platform.isNotBlank() && url.startsWith("https://"),
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Text(if (saving) "Enregistrement…" else "Enregistrer cette trace")
                    }
                }
            }
        }
        item { Text("MES TRACES (${records.size})", color = Color(0xFF43E0CF)) }
        if (records.isEmpty()) {
            item { Text("Aucune trace enregistrée. Ajoutez manuellement les liens que vous souhaitez suivre.",
                color = Color(0xFFA8B8CC)) }
        }
        items(records, key = { it.id }) { record ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101F32)),
                shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(record.platform, style = MaterialTheme.typography.titleMedium)
                            Text(record.kind, color = Color(0xFFA8B8CC), style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.Link, contentDescription = null, tint = Color(0xFF5AA7FF))
                    }
                    Text(record.url, color = Color(0xFF5AA7FF), style = MaterialTheme.typography.bodySmall)
                    Surface(shape = RoundedCornerShape(20.dp), color = Color(0xFF172B43)) {
                        Text(record.status, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            color = Color(0xFF43E0CF), style = MaterialTheme.typography.labelSmall)
                    }
                    if (record.note.isNotBlank()) Text(record.note, color = Color(0xFFA8B8CC))
                    Text("Ajouté le " + SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                        .format(Date(record.createdAt)), color = Color(0xFFA8B8CC),
                        style = MaterialTheme.typography.labelSmall)
                    HorizontalDivider(color = Color(0xFF172B43))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { pendingDelete = record }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null)
                            Text("Supprimer du registre")
                        }
                    }
                }
            }
        }
        item {
            Text("Saisie manuelle uniquement : TraceLess ne lit pas l’historique du navigateur, ne parcourt pas les comptes et ne contacte pas les plateformes. Le statut « Suppression confirmée » est une déclaration de l’utilisateur, pas une vérification automatique.",
                color = Color(0xFFA8B8CC), style = MaterialTheme.typography.bodySmall)
        }
        item {
            Text("Les entrées sont chiffrées localement avec Android Keystore. Les supprimer ici ne supprime pas le contenu sur le site concerné.",
                color = Color(0xFFFFC16B), style = MaterialTheme.typography.bodySmall)
        }
    }

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer cette entrée ?") },
            text = { Text("Cela efface uniquement la fiche locale de TraceLess, pas le contenu hébergé sur ${record.platform}.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { vault.delete(record.id) }
                            refresh()
                        } catch (e: Exception) { error = e.message ?: "Suppression impossible." }
                    }
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Annuler") } }
        )
    }
}
