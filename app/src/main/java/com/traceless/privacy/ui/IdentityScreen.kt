package com.traceless.privacy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.traceless.privacy.data.IdentityVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val IdentityPanel = Color(0xFF101F32)
private val IdentityMuted = Color(0xFFA8B8CC)
private val IdentityAccent = Color(0xFF43E0CF)

@Composable
fun IdentityScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vault = remember { IdentityVault(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var service by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var profileUrl by remember { mutableStateOf("") }
    var emailHint by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var accounts by remember { mutableStateOf(emptyList<IdentityVault.Account>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<IdentityVault.Account?>(null) }

    suspend fun refresh() {
        accounts = withContext(Dispatchers.IO) { vault.list() }
    }

    LaunchedEffect(Unit) {
        runCatching { refresh() }
            .onFailure { error = "Lecture impossible : ${it.message ?: "erreur inconnue"}" }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("IDENTITY — Mes comptes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Un inventaire privé des comptes que tu déclares toi-même. Les données sont chiffrées sur cet appareil.",
                color = IdentityMuted
            )
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = IdentityPanel), shape = RoundedCornerShape(20.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text("Ajouter un compte", color = IdentityAccent, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = service, onValueChange = { service = it.take(80) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Plateforme / service") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = username, onValueChange = { username = it.take(120) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Nom d'utilisateur ou identifiant public") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = profileUrl, onValueChange = { profileUrl = it.take(500) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Lien du profil (facultatif, https://)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = emailHint, onValueChange = { emailHint = it.take(160) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("E-mail associé (facultatif)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = note, onValueChange = { note = it.take(1000) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Note (facultatif)") },
                        minLines = 2, maxLines = 4
                    )
                    Button(
                        onClick = {
                            loading = true
                            error = null
                            message = null
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        vault.save(service, username, profileUrl, emailHint, note)
                                    }
                                    refresh()
                                    service = ""; username = ""; profileUrl = ""; emailHint = ""; note = ""
                                    message = "Compte ajouté à l'inventaire chiffré."
                                } catch (e: Exception) {
                                    error = e.message ?: "Enregistrement impossible."
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading && service.isNotBlank() && username.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (loading) "Chiffrement…" else "Enregistrer ce compte")
                    }
                }
            }
        }
        if (message != null) item { Text(message ?: "", color = IdentityAccent) }
        if (error != null) item { Text(error ?: "", color = Color(0xFFFFB6B6)) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Comptes enregistrés", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(accounts.size.toString(), color = IdentityMuted)
            }
        }
        if (accounts.isEmpty()) {
            item { Text("Aucun compte déclaré pour le moment.", color = IdentityMuted) }
        } else {
            items(accounts, key = { it.id }) { account ->
                Card(colors = CardDefaults.cardColors(containerColor = IdentityPanel), shape = RoundedCornerShape(16.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(account.service, fontWeight = FontWeight.SemiBold)
                            Text("@${account.username}", color = IdentityAccent)
                            if (account.emailHint.isNotBlank()) Text(account.emailHint, color = IdentityMuted, style = MaterialTheme.typography.bodySmall)
                            if (account.profileUrl.isNotBlank()) Text(account.profileUrl, color = IdentityMuted, style = MaterialTheme.typography.bodySmall)
                            if (account.note.isNotBlank()) Text(account.note, color = IdentityMuted, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Ajouté le " + SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(account.createdAt)),
                                color = IdentityMuted, style = MaterialTheme.typography.labelSmall
                            )
                        }
                        IconButton(onClick = { deleteTarget = account }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer ce compte", tint = Color(0xFFFFB6B6))
                        }
                    }
                }
            }
        }
        item {
            Text(
                "IDENTITY ne se connecte pas à tes comptes et ne collecte rien automatiquement. N'enregistre jamais de mot de passe, code de récupération ou jeton de session. L'inventaire est local ; la perte de la clé Android Keystore peut le rendre irrécupérable.",
                color = IdentityMuted, style = MaterialTheme.typography.bodySmall
            )
        }
    }

    deleteTarget?.let { account ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Supprimer ce compte de l'inventaire ?") },
            text = { Text("Cela supprime uniquement la fiche locale. Le compte sur la plateforme ne sera pas supprimé.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val deleted = withContext(Dispatchers.IO) { vault.delete(account.id) }
                        refresh()
                        message = if (deleted) "Fiche supprimée." else "Suppression impossible."
                    }
                }) { Text("Supprimer") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Annuler") } }
        )
    }
}
