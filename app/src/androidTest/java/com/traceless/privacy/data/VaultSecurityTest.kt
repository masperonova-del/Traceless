package com.traceless.privacy.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class VaultSecurityTest {
    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun ghostVault_roundTripsEncryptedRecordAndDeletesIt() {
        val vault = GhostVault(context)
        assertTrue(vault.deleteAll())
        val marker = "ghost-private-" + System.nanoTime()
        val saved = vault.save("Test local", marker)
        val file = File(File(context.noBackupFilesDir, "traceless_ghost_vault"), saved.id + ".ghost")
        assertTrue(file.isFile)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains(marker))
        assertEquals(marker, vault.read(saved.id)?.content)
        assertTrue(vault.list().any { it.id == saved.id && it.label == "Test local" })
        assertTrue(vault.delete(saved.id))
        assertNull(vault.read(saved.id))
        assertTrue(vault.deleteAll())
    }

    @Test
    fun ghostVault_doesNotSilentlyRecreateMissingKey() {
        val vault = GhostVault(context)
        assertTrue(vault.deleteAll())
        val saved = vault.save("Key test", "private payload")
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry("traceless_ghost_aes_v1")

        assertTrue(runCatching { vault.read(saved.id) }.isFailure)
        assertTrue(runCatching { vault.list() }.isFailure)
        assertTrue(runCatching { vault.save("Should fail", "must not replace the key") }.isFailure)
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .containsAlias("traceless_ghost_aes_v1"))
        assertTrue(vault.deleteAll())
    }

    @Test
    fun identityVault_roundTripsEncryptedAccountAndRejectsHttpUrl() {
        val vault = IdentityVault(context)
        val marker = "identity-private-" + System.nanoTime()
        val saved = vault.save("Service test", marker, "https://example.org/profile", "", "note")
        val file = File(File(context.noBackupFilesDir, "identity_vault"), saved.id + ".identity")
        assertTrue(file.isFile)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains(marker))
        val restored = vault.list().first { it.id == saved.id }
        assertEquals(marker, restored.username)
        assertEquals("https://example.org/profile", restored.profileUrl)
        assertTrue(vault.delete(saved.id))
        assertFalse(vault.list().any { it.id == saved.id })
        assertTrue(runCatching { vault.save("Service test", "user", "http://example.org/profile", "", "") }.isFailure)
    }

    @Test
    fun identityVault_doesNotSilentlyRecreateMissingKey() {
        val vault = IdentityVault(context)
        val saved = vault.save("Key test", "public-user", "", "", "")
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry("traceless.identity.v1")

        assertTrue(runCatching { vault.list() }.isFailure)
        assertTrue(runCatching { vault.save("Service test", "new-user", "", "", "") }.isFailure)
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .containsAlias("traceless.identity.v1"))
        assertTrue(vault.delete(saved.id))
    }

    @Test
    fun footprintVault_roundTripsEncryptedRecordAndRejectsUnknownStatus() {
        val vault = FootprintVault(context)
        val marker = "footprint-private-" + System.nanoTime()
        val saved = vault.save("Example", "Profil", "https://example.org/u", "À examiner", marker)
        val file = File(File(context.noBackupFilesDir, "footprint_vault"), saved.id + ".footprint")
        assertTrue(file.isFile)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains(marker))
        val restored = vault.list().first { it.id == saved.id }
        assertEquals(marker, restored.note)
        assertEquals("À examiner", restored.status)
        assertTrue(vault.delete(saved.id))
        assertFalse(vault.list().any { it.id == saved.id })
        assertTrue(runCatching { vault.save("Example", "Profil", "https://example.org/u", "status-inconnu", "") }.isFailure)
    }

    @Test
    fun footprintVault_doesNotSilentlyRecreateMissingKey() {
        val vault = FootprintVault(context)
        val saved = vault.save("Key test", "Profil", "https://example.org/u", "À examiner", "")
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry("traceless.footprint.v1")

        assertTrue(runCatching { vault.list() }.isFailure)
        assertTrue(runCatching { vault.save("Example", "Profil", "https://example.org/new", "À examiner", "") }.isFailure)
        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            .containsAlias("traceless.footprint.v1"))
        assertTrue(vault.delete(saved.id))
    }
}
