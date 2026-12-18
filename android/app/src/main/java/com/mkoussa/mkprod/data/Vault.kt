package com.mkoussa.mkprod.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Files encrypted with an AES key that lives in the Android Keystore (hardware-backed where the
 * phone has it) and never leaves it. Holds the session token, the private key, workspace keys
 * and the offline copy of each workspace. Excluded from backups (allowBackup=false).
 */
/** Encrypted key-value files: [Vault] on a device, [MemoryStore] for previews and tests. */
interface SecureStore {
    fun put(name: String, data: ByteArray)
    fun get(name: String): ByteArray?
    fun delete(name: String)
    fun deleteAll()
}

class MemoryStore : SecureStore {
    private val m = HashMap<String, ByteArray>()
    override fun put(name: String, data: ByteArray) { m[name] = data }
    override fun get(name: String) = m[name]
    override fun delete(name: String) { m.remove(name) }
    override fun deleteAll() = m.clear()
}

class Vault(context: Context) : SecureStore {
    private val dir = File(context.filesDir, "vault").apply { mkdirs() }
    private val alias = "mkprod.vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    @Synchronized
    override fun put(name: String, data: ByteArray) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(data)
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(out)
        tmp.renameTo(File(dir, "$name.bin"))
    }

    @Synchronized
    override fun get(name: String): ByteArray? {
        val f = File(dir, "$name.bin")
        if (!f.exists()) return null
        return try {
            val raw = f.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            c.doFinal(raw, 12, raw.size - 12)
        } catch (e: Exception) {
            null
        }
    }

    @Synchronized
    override fun delete(name: String) { File(dir, "$name.bin").delete() }

    @Synchronized
    override fun deleteAll() { dir.listFiles()?.forEach { it.delete() } }
}
