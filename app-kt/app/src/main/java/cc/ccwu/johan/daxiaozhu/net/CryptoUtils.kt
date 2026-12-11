package cc.ccwu.johan.daxiaozhu.net

import android.util.Base64
import java.math.BigInteger
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {

    private const val CAS_MODULUS_HEX =
        "00b5eeb166e069920e80bebd1fea4829d3d1f3216f2aabe79b6c47a3c18dcee5" +
        "fd22c2e7ac519cab59198ece036dcf289ea8201e2a0b9ded307f8fb704136eaeb" +
        "670286f5ad44e691005ba9ea5af04ada5367cd724b5a26fdb5120cc95b6431604" +
        "bd219c6b7d83a6f8f24b43918ea988a76f93c333aa5a20991493d4eb1117e7b1"

    private const val CX_AES_KEY = "u2oh6Vu^HWe4_AES"

    private fun casChunkSize(): Int {
        var rem = CAS_MODULUS_HEX.length
        var top = 0
        var idx = 0
        while (rem > 0) {
            val part = CAS_MODULUS_HEX.substring((rem - 4).coerceAtLeast(0), rem)
            val v = part.toIntOrNull(16) ?: 0
            if (v != 0) top = idx
            idx++
            rem -= 4
        }
        return 2 * top
    }

    /** 升达 CAS 登录专用 2048 位 RSA 加密 */
    fun casRsaHex(pwd: String): String {
        if (pwd.isEmpty()) return ""
        val chunk = casChunkSize()
        if (chunk <= 0) return ""
        val n = BigInteger(CAS_MODULUS_HEX, 16)
        val e = BigInteger.valueOf(65537)
        val codes = IntArray(pwd.length) { pwd[it].code }
        var padded = codes.size
        if (padded % chunk != 0) padded += chunk - (padded % chunk)
        val out = StringBuilder()
        var off = 0
        while (off < padded) {
            var acc = BigInteger.ZERO
            val end = minOf(off + chunk, padded)
            var r = off
            while (r + 1 < end) {
                val lo = if (r < codes.size) codes[r] else 0
                val hi = if (r + 1 < codes.size) codes[r + 1] else 0
                val word = lo + (hi shl 8)
                if (word != 0) {
                    acc = acc.or(BigInteger.valueOf(word.toLong()).shiftLeft(16 * ((r - off) / 2)))
                }
                r += 2
            }
            var hex = acc.modPow(e, n).toString(16)
            while (hex.length % 4 != 0) hex = "0$hex"
            out.append(hex)
            off += chunk
        }
        return out.toString()
    }

    /** 学习通登录专用 AES-CBC + PKCS5Padding */
    fun cxAesB64(pwd: String): String {
        return try {
            val keyBytes = CX_AES_KEY.toByteArray(Charsets.UTF_8)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(keyBytes))
            val enc = cipher.doFinal(pwd.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(enc, Base64.NO_WRAP)
        } catch (_: Throwable) {
            ""
        }
    }
}
