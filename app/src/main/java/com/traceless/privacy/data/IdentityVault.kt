package com.traceless.privacy.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted, local-first inventory of accounts explicitly entered by the user.
 * Credentials, passwords, recovery codes and session tokens are deliberately
 * excluded from this model.
 */
class IdentityVault(context: Context) {
    private val directory = File(context.applicationContext.noBackupFilesDir, DIRECTORY)

    data class Account(
        val id: String,
        val service: String,
        val username: String,
        val profileUrl: String,
        val emailHint: String,
        val note: String,
        val createdAt: Long
    )

    @Synchronized
    @Throws(IOException::class)
    fun save(
        service: String,
        username: String,
        profileUrl: String,
        emailHint: String,
        note: String
    ): Account {
        val cleanService = service.trim()
        val cleanUsername = username.trim()
        require(cleanService.isNotEmpty()) { "Le nom du service est obligatoire." }
        require(cleanUsername.isNotEmpty()) { "L'identifiant public est obligatoire." }
        require(cleanService.length <= 80) { "Nom du service trop long." }
        require(cleanUsername.length <= 120) { "Identifiant trop long." }
        require(profileUrl.length <= 500 && emailHint.length <= 160 && note.length <= 1000) {
            "Un champ dépasse la taille autorisée."
        }
        if (profileUrl.isNotBlank()) {
            require(profileUrl.startsWith("https://")) { "L'adresse du profil doit commencer par https://." }
        }
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Impossible de créer l'inventaire local.")

        val account = Account(
            UUID.randomUUID().toString(), cleanService, cleanUsername,
            profileUrl.trim(), emailHint.trim(), note.trim(), System.currentTimeMillis()
        )
        val plain = ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { out ->
                out.writeUTF(account.service)
                out.writeUTF(account.username)
                out.writeUTF(account.profileUrl)
                out.writeUTF(account.emailHint)
                out.writeUTF(account.note)
                out.writeLong(account.createdAt)
            }
            bytes.toByteArray()
        }
        val target = File(directory, account.id + EXT)
        val temp = File(directory, "." + account.id + ".tmp")
        var encrypted: ByteArray? = null
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val ciphertext = cipher.doFinal(plain)
            encrypted = ciphertext
            val iv = cipher.iv ?: throw IOException("Vecteur de chiffrement absent.")
            FileOutputStream(temp).use { stream ->
                DataOutputStream(stream).use { out ->
                    out.writeInt(MAGIC)
                    out.writeByte(VERSION)
                    out.writeByte(iv.size)
                    out.write(iv)
                    out.writeInt(ciphertext.size)
                    out.write(ciphertext)
                    out.flush()
                    stream.fd.sync()
                }
            }
            if (!temp.renameTo(target)) throw IOException("Impossible d'enregistrer ce compte.")
            return account
        } finally {
            temp.delete()
            plain.fill(0)
            encrypted?.fill(0)
        }
    }

    @Synchronized
    fun list(): List<Account> {
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(EXT) }
            .map { readFile(it) }
            .sortedByDescending { it.createdAt }
    }

    @Synchronized
    fun delete(id: String): Boolean {
        if (!UUID_REGEX.matches(id)) return false
        val file = File(directory, id + EXT)
        return !file.exists() || file.delete()
    }

    private fun readFile(file: File): Account {
        require(file.length() in 32L..MAX_FILE_BYTES) { "Fichier d'identité invalide." }
        val id = file.name.removeSuffix(EXT)
        require(UUID_REGEX.matches(id)) { "Identifiant d'entrée invalide." }
        val bytes = file.readBytes()
        var encrypted: ByteArray? = null
        var plain: ByteArray? = null
        try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            require(input.readInt() == MAGIC) { "Format d'identité inconnu." }
            require(input.readUnsignedByte() == VERSION) { "Version non prise en charge." }
            val ivSize = input.readUnsignedByte()
            require(ivSize == IV_BYTES) { "Vecteur d'initialisation invalide." }
            val iv = ByteArray(ivSize)
            input.readFully(iv)
            val size = input.readInt()
            require(size in 16..MAX_FILE_BYTES.toInt() && size == input.available()) { "Entrée tronquée." }
            val ciphertext = ByteArray(size)
            encrypted = ciphertext
            input.readFully(ciphertext)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(TAG_BITS, iv))
            val decrypted = cipher.doFinal(ciphertext)
            plain = decrypted
            val data = DataInputStream(ByteArrayInputStream(decrypted))
            val service = data.readUTF()
            val username = data.readUTF()
            val profileUrl = data.readUTF()
            val emailHint = data.readUTF()
            val note = data.readUTF()
            val createdAt = data.readLong()
            require(data.available() == 0) { "Données supplémentaires inattendues." }
            return Account(id, service, username, profileUrl, emailHint, note, createdAt)
        } finally {
            bytes.fill(0)
            encrypted?.fill(0)
            plain?.fill(0)
        }
    }

    private fun getExistingKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return store.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IOException("La clé de l’inventaire est indisponible. Les données ne peuvent pas être déchiffrées.")
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        if (directory.listFiles().orEmpty().any { it.isFile && it.name.endsWith(EXT) }) {
            throw IOException("Des fiches chiffrées existent mais leur clé est absente. Nouvelle clé refusée pour protéger les anciennes données.")
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val DIRECTORY = "identity_vault"
        private const val EXT = ".identity"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "traceless.identity.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MAGIC = 0x54524944
        private const val VERSION = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val MAX_FILE_BYTES = 16_384L
        private val UUID_REGEX = Regex("^[0-9a-fA-F-]{36}$")
    }
}
