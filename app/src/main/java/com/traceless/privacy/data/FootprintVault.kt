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
 * User-managed register of public URLs the user wants to review.
 * TraceLess does not crawl platforms or collect browser history.
 */
class FootprintVault(context: Context) {
    private val directory = File(context.applicationContext.noBackupFilesDir, DIRECTORY)

    data class Record(
        val id: String,
        val platform: String,
        val kind: String,
        val url: String,
        val status: String,
        val note: String,
        val createdAt: Long
    )

    @Synchronized
    @Throws(IOException::class)
    fun save(platform: String, kind: String, url: String, status: String, note: String): Record {
        val cleanPlatform = platform.trim()
        val cleanUrl = url.trim()
        require(cleanPlatform.isNotEmpty()) { "La plateforme est obligatoire." }
        require(cleanUrl.startsWith("https://")) { "Le lien doit commencer par https://." }
        require(cleanPlatform.length <= 80 && kind.length <= 40 && cleanUrl.length <= 1000 &&
            status.length <= 40 && note.length <= 1000) { "Un champ dépasse la taille autorisée." }
        require(status in STATUSES) { "Statut non reconnu." }
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Impossible de créer le registre local.")

        val record = Record(UUID.randomUUID().toString(), cleanPlatform, kind.trim(),
            cleanUrl, status, note.trim(), System.currentTimeMillis())
        val plain = ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { out ->
                out.writeUTF(record.platform)
                out.writeUTF(record.kind)
                out.writeUTF(record.url)
                out.writeUTF(record.status)
                out.writeUTF(record.note)
                out.writeLong(record.createdAt)
            }
            bytes.toByteArray()
        }
        val target = File(directory, record.id + EXT)
        val temp = File(directory, "." + record.id + ".tmp")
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
            if (!temp.renameTo(target)) throw IOException("Impossible d'enregistrer cette trace.")
            return record
        } finally {
            temp.delete()
            plain.fill(0)
            encrypted?.fill(0)
        }
    }

    @Synchronized
    fun list(): List<Record> {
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

    private fun readFile(file: File): Record {
        require(file.length() in 32L..MAX_FILE_BYTES) { "Fichier de trace invalide." }
        val id = file.name.removeSuffix(EXT)
        require(UUID_REGEX.matches(id)) { "Identifiant d'entrée invalide." }
        val bytes = file.readBytes()
        var encrypted: ByteArray? = null
        var plain: ByteArray? = null
        try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            require(input.readInt() == MAGIC) { "Format de trace inconnu." }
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
            val platform = data.readUTF()
            val kind = data.readUTF()
            val url = data.readUTF()
            val status = data.readUTF()
            val note = data.readUTF()
            val createdAt = data.readLong()
            require(data.available() == 0) { "Données supplémentaires inattendues." }
            require(status in STATUSES) { "Statut de trace invalide." }
            return Record(id, platform, kind, url, status, note, createdAt)
        } finally {
            bytes.fill(0)
            encrypted?.fill(0)
            plain?.fill(0)
        }
    }

    private fun getExistingKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return store.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IOException("La clé du registre est indisponible. Les données ne peuvent pas être déchiffrées.")
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        if (directory.listFiles().orEmpty().any { it.isFile && it.name.endsWith(EXT) }) {
            throw IOException("Des fiches chiffrées existent mais leur clé est absente. Nouvelle clé refusée pour protéger les anciennes données.")
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        val STATUSES = listOf("À examiner", "Demande préparée", "Demande envoyée", "Suppression confirmée", "Action impossible")
        private const val DIRECTORY = "footprint_vault"
        private const val EXT = ".footprint"
        private const val KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "traceless.footprint.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MAGIC = 0x54524650
        private const val VERSION = 1
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val MAX_FILE_BYTES = 16_384L
        private val UUID_REGEX = Regex("^[0-9a-fA-F-]{36}$")
    }
}
