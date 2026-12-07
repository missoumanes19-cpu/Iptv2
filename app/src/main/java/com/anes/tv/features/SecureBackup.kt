package com.anes.tv.features

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.anes.tv.data.Store
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM backup. The key never leaves Android Keystore; backups are restorable on this device. */
class SecureBackup(context: Context) {
    private val app = context.applicationContext
    private val alias = "anes_tv_backup_v1"
    private val store = Store(app)

    fun exportEncrypted(output: OutputStream) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(store.exportSnapshot().toByteArray(Charsets.UTF_8))
        output.buffered().use { out ->
            out.write(MAGIC)
            out.write(cipher.iv.size)
            out.write(cipher.iv)
            out.write(encrypted)
            out.flush()
        }
    }

    fun importEncrypted(input: InputStream) {
        val bytes = input.use { it.readBytes() }
        require(bytes.size > MAGIC.size + 1 + 12 + 16) { "ملف النسخة الاحتياطية غير صالح" }
        require(bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) { "صيغة النسخة الاحتياطية غير معروفة" }
        val ivLength = bytes[MAGIC.size].toInt() and 0xff
        require(ivLength in 12..16 && bytes.size > MAGIC.size + 1 + ivLength + 16) { "بيانات النسخة غير مكتملة" }
        val ivStart = MAGIC.size + 1
        val iv = bytes.copyOfRange(ivStart, ivStart + ivLength)
        val encrypted = bytes.copyOfRange(ivStart + ivLength, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val json = cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        store.restoreSnapshot(json)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    companion object { private val MAGIC = "ANESBK01".toByteArray(Charsets.US_ASCII) }
}
