package com.visionnative.glasses

import android.test.AndroidTestCase
import com.visionnative.glasses.ai.CredentialVault
import java.io.File
import java.util.UUID

@Suppress("DEPRECATION")
class CredentialVaultTest : AndroidTestCase() {
    private lateinit var name: String
    private lateinit var vault: CredentialVault
    private fun generated() = "sk-" + UUID.randomUUID().toString().replace("-", "")
    override fun setUp() { super.setUp(); name = "test-" + UUID.randomUUID(); vault = CredentialVault(context, name) }
    override fun tearDown() { vault.delete(); super.tearDown() }
    fun testEncryptedRoundTripAndNoPlaintextInFile() { val secret = generated(); vault.store(secret); assertTrue(vault.hasKey()); assertTrue(vault.read() == secret); val encoded = File(context.noBackupFilesDir, "$name-key-v1.bin").readBytes().toString(Charsets.ISO_8859_1); assertFalse(encoded.contains(secret)) }
    fun testReplaceAndInvalidReplacementPreserveKey() { val first = generated(); vault.store(first); assertTrue(runCatching { vault.store("invalid") }.isFailure); assertTrue(vault.read() == first); val next = generated(); vault.store(next); assertTrue(vault.read() == next) }
    fun testDeletionAndTamperingFailClosed() { vault.store(generated()); val file = File(context.noBackupFilesDir, "$name-key-v1.bin"); val bytes = file.readBytes(); bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte(); file.writeBytes(bytes); assertTrue(runCatching { vault.read() }.isFailure); vault.delete(); assertFalse(vault.hasKey()); assertTrue(runCatching { vault.read() }.isFailure) }
    fun testFreshIvForEachSave() { val secret = generated(); val file = File(context.noBackupFilesDir, "$name-key-v1.bin"); vault.store(secret); val first = file.readBytes(); vault.store(secret); assertFalse(first.contentEquals(file.readBytes())) }
}
