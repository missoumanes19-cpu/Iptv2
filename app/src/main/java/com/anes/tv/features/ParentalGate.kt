package com.anes.tv.features

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** PBKDF2-HMAC-SHA256 PIN verifier; only the salt and derived hash are persisted. */
class ParentalGate(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("anes_parental", Context.MODE_PRIVATE)
    val isConfigured: Boolean get() = prefs.contains("pin_hash")

    fun setPin(pin: CharArray) {
        require(pin.size in 4..12 && pin.all(Char::isDigit)) { "رمز PIN يجب أن يكون من 4 إلى 12 رقماً" }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val hash = derive(pin, salt)
        prefs.edit().putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP)).apply()
        pin.fill('\u0000')
    }

    fun verify(pin: CharArray): Boolean {
        val salt = prefs.getString("pin_salt", null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        val expected = prefs.getString("pin_hash", null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        if (salt == null || expected == null) { pin.fill('\u0000'); return false }
        val actual = derive(pin, salt)
        pin.fill('\u0000')
        return actual.size == expected.size && actual.indices.fold(true) { ok, i -> ok and (actual[i] == expected[i]) }
    }

    fun clear() { prefs.edit().clear().apply() }

    private fun derive(pin: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin, salt, 210_000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}
