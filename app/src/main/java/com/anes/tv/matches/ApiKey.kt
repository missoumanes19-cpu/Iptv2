package com.anes.tv.matches

/** Obfuscation only: keeps the key out of plain-text searches, not away from a determined reverse engineer. */
internal object ApiKey {
    private val a = intArrayOf(11, 155, 47, 7, 127, 137, 226, 13, 45, 32, 5, 114, 194, 194, 56, 169, 40, 102, 173, 77, 240, 56, 151, 147, 193, 49, 159, 160, 236, 235, 28, 65)
    private val b = intArrayOf(58, 162, 28, 49, 29, 187, 219, 60, 28, 18, 50, 75, 245, 247, 90, 200, 77, 5, 155, 46, 146, 92, 160, 166, 245, 9, 167, 150, 218, 137, 36, 116)
    val value: String get() = String(CharArray(a.size) { (a[it] xor b[it]).toChar() })
}
