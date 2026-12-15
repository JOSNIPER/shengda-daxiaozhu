package cc.ccwu.johan.daxiaozhu.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 凭据本地加密：AES-256-GCM，密钥由 Android Keystore 生成且不可导出。
 *
 * 旧版 Kotlin 直接把教务/学习通密码明文写进 SharedPreferences，界面却宣称
 * 「凭据仅加密/本地保存在本机」。这里补上真正的加密，让文案不再是空话。
 *
 *  ciphertext 格式： Base64( "v1:" + 12字节IV + 密文+tag )
 *  解密失败（换机、Keystore 被清、数据被篡改）返回 null，调用方引导用户重输，
 *  而不是把明文或乱码当成密码送去登录。
 */
object CredentialCipher {
    private const val KEY_ALIAS = "dzx_cred_aes"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        kg.init(spec)
        return kg.generateKey()
    }

    fun encrypt(ctx: Context, plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance(
                "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_GCM}/${KeyProperties.ENCRYPTION_PADDING_NONE}"
            )
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val out = ByteArray(3 + iv.size + enc.size)
            "v1:".toByteArray(Charsets.US_ASCII).copyInto(out, 0)
            iv.copyInto(out, 3)
            enc.copyInto(out, 3 + iv.size)
            Base64.encodeToString(out, Base64.NO_WRAP)
        } catch (_: Throwable) {
            ""
        }
    }

    /**
     * 判断是否为密文：加密产物是 Base64("v1:" + IV + 密文)，
     * Base64 字符串本身不会以 "v1:" 开头，必须先解码再看前缀。
     */
    fun isEncrypted(stored: String): Boolean {
        if (stored.isBlank()) return false
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            raw.size >= 3 && String(raw.copyOfRange(0, 3), Charsets.US_ASCII) == "v1:"
        } catch (_: Throwable) {
            false
        }
    }

    /** 兼容迁移：明文历史值原样返回；密文解不开返回 null。 */
    @Suppress("UNUSED_PARAMETER")
    fun decrypt(ctx: Context, stored: String): String? {
        if (stored.isEmpty()) return ""
        // 历史明文（不是 v1: 密文）原样沿用，下次保存时会被加密覆盖。
        if (!isEncrypted(stored)) return stored
        return try {
            val raw = Base64.decode(stored, Base64.NO_WRAP)
            if (raw.size < 3 + IV_LEN) return null
            val iv = raw.copyOfRange(3, 3 + IV_LEN)
            val enc = raw.copyOfRange(3 + IV_LEN, raw.size)
            val cipher = Cipher.getInstance(
                "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_GCM}/${KeyProperties.ENCRYPTION_PADDING_NONE}"
            )
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(enc), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }
}
