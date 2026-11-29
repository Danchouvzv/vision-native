package com.visionnative.glasses.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.visionnative.glasses.network.ServiceFailure
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Ciphertext only in noBackupFilesDir; encryption key stays with Android Keystore. */
class CredentialVault(context: Context, namespace: String = "openai") {
    private val file: AtomicFile
    private val alias: String
    init {
        require(namespace.matches(Regex("[A-Za-z0-9-]{1,80}")))
        file = AtomicFile(File(context.noBackupFilesDir, "$namespace-key-v1.bin"))
        alias = "com.visionnative.glasses.$namespace.encryption.v1"
    }
    @Synchronized fun hasKey(): Boolean = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()
    @Synchronized fun store(secret: String) {
        if (!validSecret(secret)) throw ServiceFailure("KEY_FORMAT", "INVALID KEY FORMAT — USE A NEW OPENAI KEY")
        val plain = secret.toByteArray(Charsets.UTF_8)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
            cipher.updateAAD(AAD)
            val encrypted = cipher.doFinal(plain)
            val bytes = ByteArrayOutputStream().use { buffer ->
                DataOutputStream(buffer).use { it.writeInt(MAGIC); it.writeInt(cipher.iv.size); it.write(cipher.iv); it.writeInt(encrypted.size); it.write(encrypted) }
                buffer.toByteArray()
            }
            val verify = decrypt(bytes)
            try { check(MessageDigest.isEqual(plain, verify)) } finally { verify.fill(0) }
            val stream = file.startWrite()
            try { stream.write(bytes); file.finishWrite(stream) } catch (e: Exception) { file.failWrite(stream); throw e }
        } catch (e: ServiceFailure) { throw e }
        catch (_: Exception) { throw ServiceFailure("KEY_STORAGE", "KEY STORAGE FAILED — RETRY USB SETUP") }
        finally { plain.fill(0) }
    }
    @Synchronized fun read(): String {
        if (!hasKey()) throw ServiceFailure("KEY_MISSING", "API KEY NOT SET — OPEN API KEY SETTINGS")
        try {
            val encoded = file.openRead().use { input -> val bytes = input.readBytes(); require(bytes.size <= 2048); bytes }
            val plain = decrypt(encoded)
            return try { plain.toString(Charsets.UTF_8).also { require(validSecret(it)) } } finally { plain.fill(0) }
        } catch (_: Exception) { throw ServiceFailure("KEY_UNREADABLE", "SAVED KEY UNREADABLE — REPLACE VIA USB") }
    }
    @Synchronized fun delete() {
        try {
            file.delete()
            check(!hasKey())
            val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keystore.containsAlias(alias)) keystore.deleteEntry(alias)
        } catch (_: Exception) { throw ServiceFailure("KEY_DELETE", "KEY DELETE FAILED — RETRY") }
    }
    private fun encryptionKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build())
            generateKey()
        }
    }
    private fun decrypt(encoded: ByteArray): ByteArray = DataInputStream(ByteArrayInputStream(encoded)).use { input ->
        require(input.readInt() == MAGIC)
        val ivSize = input.readInt(); require(ivSize == 12)
        val iv = ByteArray(ivSize).also { input.readFully(it) }
        val size = input.readInt(); require(size in 16..1024 && size == input.available())
        val ciphertext = ByteArray(size).also { input.readFully(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD)
        cipher.doFinal(ciphertext)
    }
    companion object {
        private const val MAGIC = 0x564e4b31
        private val AAD = "com.visionnative.glasses/openai/v1".toByteArray()
        fun validSecret(secret: String) = CredentialRules.validSecret(secret)
    }
}
