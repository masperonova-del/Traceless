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
 * GHOST is an explicit, user-controlled local vault.
 *
 * Only records deliberately saved by the user are stored. No browsing history,
 * searches, background activity or third-party data is collected by this class.
 * Record contents and labels are encrypted with AES-GCM; the AES key is managed
 * by Android Keystore and is never written to the vault directory.
 */
class GhostVault(context: Context) {
    private val directory = File(context.applicationContext.noBackupFilesDir, DIRECTORY_NAME)

    data class Entry(
        val id: String,
        val label: String,
        val content: String,
        val createdAt: Long
    )

    data class EntrySummary(
        val id: String,
        val label: String,
        val createdAt: Long
    )

    /**
     * Saves a record explicitly supplied by the caller.
     * The label and content are both encrypted before being written to disk.
     */
    @Synchronized
    @Throws(IOException::class)
    fun save(label: String, content: String): EntrySummary {
        require(label.isNotBlank()) { "Le titre ne peut pas être vide." }
        require(label.length <= MAX_LABEL_CHARS) { "Le titre est trop long." }
        require(content.isNotBlank()) { "Le contenu ne peut pas être vide." }
        require(content.toByteArray(Charsets.UTF_8).size <= MAX_CONTENT_BYTES) {
            "Le contenu dépasse la limite autorisée."
        }

        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Impossible de créer le coffre local.")
        }

        val id = UUID.randomUUID().toString()
        val createdAt = System.currentTimeMillis()
        val plain = ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { output ->
                output.writeUTF(label)
                output.writeUTF(content)
            }
            bytes.toByteArray()
        }

        val target = File(directory, "$id$FILE_EXTENSION")
        val temporary = File(directory, ".$id.tmp")
        var encrypted: ByteArray? = null
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            encrypted = cipher.doFinal(plain)
            val iv = cipher.iv ?: throw IOException("Le vecteur d'initialisation est absent.")

            FileOutputStream(temporary).use { stream ->
                DataOutputStream(stream).use { output ->
                    output.writeInt(FILE_MAGIC)
                    output.writeByte(FILE_VERSION)
                    output.writeByte(iv.size)
                    output.write(iv)
                    output.writeInt(encrypted.size)
                    output.write(encrypted)
                    output.flush()
                    stream.fd.sync()
                }
            }
            if (!temporary.renameTo(target)) {
                throw IOException("Impossible d'enregistrer l'entrée chiffrée.")
            }
            return EntrySummary(id, label, createdAt)
        } finally {
            if (temporary.exists()) temporary.delete()
            plain.fill(0)
            encrypted?.fill(0)
        }
    }

    /** Returns summaries by decrypting each explicitly saved record locally. */
    @Synchronized
    fun list(): List<EntrySummary> {
        if (!directory.isDirectory) return emptyList()
        return directory.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.endsWith(FILE_EXTENSION) }
            .map { file ->
                val entry = readEntry(file)
                EntrySummary(entry.id, entry.label, entry.createdAt)
            }
            .sortedByDescending { it.createdAt }
    }

    /** Reads one record by its opaque identifier. */
    @Synchronized
    fun read(id: String): Entry? {
        val safeId = validateId(id) ?: return null
        val file = File(directory, "$safeId$FILE_EXTENSION")
        if (!file.isFile) return null
        return readEntry(file)
    }

    /** Deletes only the selected vault record. */
    @Synchronized
    fun delete(id: String): Boolean {
        val safeId = validateId(id) ?: return false
        val file = File(directory, "$safeId$FILE_EXTENSION")
        return !file.exists() || file.delete()
    }

    /**
     * Deletes every user-saved vault record and then removes the encryption key.
     * If a file cannot be deleted, the key is retained so remaining records are
     * not silently made unreadable.
     */
    @Synchronized
    fun deleteAll(): Boolean {
        if (directory.exists()) {
            val files = directory.listFiles().orEmpty()
            if (files.any { it.isFile && !it.delete() }) return false
            if (!directory.delete() && directory.exists()) return false
        }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) keyStore.deleteEntry(KEY_ALIAS)
        return true
    }

    private fun readEntry(file: File): Entry {
        require(file.length() in MIN_FILE_BYTES..MAX_FILE_BYTES) { "Fichier du coffre invalide." }
        val id = file.name.removeSuffix(FILE_EXTENSION)
        require(validateId(id) != null) { "Identifiant invalide." }

        val bytes = file.readBytes()
        var encrypted: ByteArray? = null
        var plain: ByteArray? = null
        try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            require(input.readInt() == FILE_MAGIC) { "Format du coffre inconnu." }
            require(input.readUnsignedByte() == FILE_VERSION) { "Version du coffre non prise en charge." }
            val ivLength = input.readUnsignedByte()
            require(ivLength == GCM_IV_BYTES) { "Vecteur d'initialisation invalide." }
            val iv = ByteArray(ivLength)
            input.readFully(iv)
            val encryptedLength = input.readInt()
            require(encryptedLength in MIN_ENCRYPTED_BYTES..MAX_ENCRYPTED_BYTES) {
                "Taille chiffrée invalide."
            }
            require(encryptedLength == input.available()) { "Fichier du coffre tronqué ou mal formé." }
            val ciphertext = ByteArray(encryptedLength)
            encrypted = ciphertext
            input.readFully(ciphertext)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getExistingKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            val decrypted = cipher.doFinal(ciphertext)
            plain = decrypted
            val payload = DataInputStream(ByteArrayInputStream(decrypted))
            val label = payload.readUTF()
            val content = payload.readUTF()
            require(payload.available() == 0) { "Contenu du coffre invalide." }
            return Entry(id, label, content, file.lastModified())
        } finally {
            plain?.fill(0)
            encrypted?.fill(0)
            bytes.fill(0)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        if (directory.listFiles().orEmpty().any { it.isFile && it.name.endsWith(FILE_EXTENSION) }) {
            throw IOException("Des données chiffrées existent mais leur clé est absente. Nouvelle clé refusée pour protéger les anciennes données.")
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun getExistingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IOException("La clé du coffre est indisponible. Les données ne peuvent pas être déchiffrées.")
    }

    private fun validateId(id: String): String? = runCatching {
        UUID.fromString(id).toString().takeIf { it == id }
    }.getOrNull()

    private companion object {
        const val DIRECTORY_NAME = "traceless_ghost_vault"
        const val FILE_EXTENSION = ".ghost"
        const val KEY_ALIAS = "traceless_ghost_aes_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FILE_MAGIC = 0x54474854 // TGHT
        const val FILE_VERSION = 1
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val MAX_LABEL_CHARS = 80
        const val MAX_CONTENT_BYTES = 32 * 1024
        const val MIN_FILE_BYTES = 4L + 1 + 1 + GCM_IV_BYTES + 4 + 16
        const val MAX_FILE_BYTES = 40L * 1024
        const val MIN_ENCRYPTED_BYTES = 16
        const val MAX_ENCRYPTED_BYTES = 34 * 1024
    }
}
