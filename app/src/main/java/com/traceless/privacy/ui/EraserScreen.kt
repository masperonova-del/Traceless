package com.traceless.privacy.ui

import android.content.ClipData
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

private val EraserMuted = Color(0xFFA8B8CC)
private val EraserAccent = Color(0xFF43E0CF)

@Composable
fun EraserScreen(modifier: Modifier = Modifier) {
    var platform by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var requestType by remember { mutableStateOf("Suppression du compte et des données associées") }
    var extra by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val options = listOf(
        "Suppression du compte et des données associées",
        "Suppression d’un contenu précis",
        "Accès à mes données personnelles",
        "Rectification de données personnelles",
        "Retrait d’un résultat ou d’une page me concernant"
    )
    val request = buildString {
        appendLine("Objet : Demande — $requestType")
        appendLine()
        appendLine("Bonjour,")
        appendLine()
        appendLine("Je vous contacte au sujet de mon compte ou contenu sur votre service.")
        appendLine("Plateforme : ${platform.ifBlank { "[nom du service]" }}")
        appendLine("Compte / profil concerné : ${account.ifBlank { "[lien du profil ou identifiant public]" }}")
        if (email.isNotBlank()) appendLine("Adresse de contact associée : $email")
        appendLine()
        appendLine("Je souhaite exercer les droits applicables à mes données personnelles et vous demande de m’indiquer la procédure officielle permettant de traiter cette demande.")
        appendLine("Demande précise : $requestType.")
        if (extra.isNotBlank()) {
            appendLine()
            appendLine("Précisions :")
            appendLine(extra)
        }
        appendLine()
        appendLine("Merci de confirmer la réception de cette demande et de m’indiquer les suites qui lui seront données.")
        appendLine()
        appendLine("Cordialement,")
        append("[Votre nom ou pseudonyme]")
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("ERASER", style = MaterialTheme.typography.headlineMedium)
            Text("Préparer une demande de retrait ou d’exercice de droits auprès d’un service.",
                color = EraserMuted)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101F32)),
                shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Informations de la demande", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(platform, { platform = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Plateforme / service") }, singleLine = true)
                    OutlinedTextField(account, { account = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Lien du profil ou contenu concerné") }, singleLine = true)
                    OutlinedTextField(email, { email = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("E-mail de contact (facultatif)") }, singleLine = true)
                    Text("Type de demande", color = EraserMuted)
                    Box {
                        OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(requestType, modifier = Modifier.weight(1f))
                            Text("⌄")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            options.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = {
                                    requestType = option
                                    menuOpen = false
                                })
                            }
                        }
                    }
                    OutlinedTextField(extra, { extra = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Précisions utiles (facultatif)") }, minLines = 3)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF101F32)),
                shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Aperçu du message", style = MaterialTheme.typography.titleLarge)
                    Text(request, color = Color(0xFFEAF0F7), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { clipboard.setText(AnnotatedString(request)) },
                        modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Copier la demande")
                    }
                }
            }
        }
        item {
            Text("ERASER ne transmet rien automatiquement. Vérifiez l’adresse officielle du destinataire et adaptez le texte avant l’envoi. Un service peut demander une vérification d’identité proportionnée. Ne fournissez jamais votre mot de passe, code de connexion ou pièce d’identité dans un canal non officiel.",
                color = Color(0xFFFFC16B), style = MaterialTheme.typography.bodySmall)
        }
        item {
            Text("Les droits et délais applicables dépendent du pays, du service et du type de demande. Ce modèle n’est pas une garantie de suppression.",
                color = EraserMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
