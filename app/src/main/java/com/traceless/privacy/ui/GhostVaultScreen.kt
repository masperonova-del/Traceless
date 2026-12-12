package com.traceless.privacy.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.traceless.privacy.data.GhostVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GhostPanel = Color(0xFF101F32)
private val GhostTurquoise = Color(0xFF43E0CF)
private val GhostMuted = Color(0xFFA8B8CC)

@Composable
fun GhostVaultScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vault = remember { GhostVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(emptyList<GhostVault.EntrySummary>()) }
    var openedEntry by remember { mutableStateOf<GhostVault.Entry?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    suspend fun refreshEntries() {
        entries = withContext(Dispatchers.IO) { vault.list() }
    }

    LaunchedEffect(Unit) {
        runCatching { refreshEntries() }
            .onFailure { error = "Impossible de lire le coffre : ${it.message ?: "erreur inconnue"}" }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("GHOST — Coffre personnel", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Enregistre uniquement les notes que tu choisis de conserver. Les titres et contenus sont chiffrés localement.",
                color = GhostMuted
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = GhostPanel), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Nouvelle note", color = GhostTurquoise, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(80) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Titre") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Note personnelle") },
                        minLines = 3,
                        maxLines = 7,
                        supportingText = { Text("32 Ko maximum. Ne stocke pas de mots de passe ni de codes de récupération ici.") }
                    )
                    Button(
                        onClick = {
                            loading = true
                            error = null
                            notice = null
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { vault.save(label.trim(), note) }
                                    refreshEntries()
                                    label = ""
                                    note = ""
                                    notice = "Note chiffrée enregistrée sur cet appareil."
                                } catch (e: Exception) {
                                    error = e.message ?: "Enregistrement impossible."
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading && label.isNotBlank() && note.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (loading) "Chiffrement…" else "Enregistrer dans GHOST")
                    }
                }
            }
        }
        if (notice != null) {
            item { Text(notice ?: "", color = GhostTurquoise, style = MaterialTheme.typography.bodySmall) }
        }
        if (error != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF38252A))) {
                    Text(error ?: "", modifier = Modifier.padding(14.dp), color = Color(0xFFFFB6B6))
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Notes enregistrées", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(entries.size.toString(), color = GhostMuted)
            }
        }
        if (entries.isEmpty()) {
            item {
                Text("Le coffre est vide. Aucune donnée n'est enregistrée automatiquement.", color = GhostMuted)
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = GhostPanel), shape = RoundedCornerShape(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(entry.label, fontWeight = FontWeight.SemiBold)
                            Text(
                                SimpleDateFormat("dd/MM/yyyy à HH:mm", Locale.getDefault()).format(Date(entry.createdAt)),
                                color = GhostMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = {
                            scope.launch {
                                openedEntry = withContext(Dispatchers.IO) { vault.read(entry.id) }
                                if (openedEntry == null) error = "Cette note ne peut pas être déchiffrée."
                            }
                        }) { Text("Voir") }
                        IconButton(onClick = { pendingDelete = entry.id }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer la note", tint = Color(0xFFFFB6B6))
                        }
                    }
                }
            }
        }
        item {
            Text(
                "GHOST ne collecte pas les recherches, l'historique ou l'activité en arrière-plan. Les données du coffre restent locales ; la perte de la clé Android Keystore peut rendre les notes irrécupérables.",
                color = GhostMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    openedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { openedEntry = null },
            title = { Text(entry.label) },
            text = { Text(entry.content) },
            confirmButton = {
                TextButton(onClick = { openedEntry = null }) { Text("Fermer") }
            }
        )
    }

    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Supprimer cette note ?") },
            text = { Text("Cette action supprime définitivement l'entrée sélectionnée du coffre local.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        val deleted = withContext(Dispatchers.IO) { vault.delete(id) }
                        refreshEntries()
                        notice = if (deleted) "Note supprimée." else "La suppression a échoué."
                    }
                }) { Text("Supprimer") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Annuler") }
            }
        )
    }
}
