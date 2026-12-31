package com.example.security

import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

object SecurityConstants {
    // Master Bootstrap Setup Key for First-Run Owner Initialization
    const val MASTER_BOOTSTRAP_KEY = "PRUEBA1-MASTER-2026"
    const val TENANT_INTERNAL = "tenant_internal"
    private const val PBKDF2_ITERATIONS = 65_536
    private const val KEY_LENGTH_BITS = 256

    fun hashPassword(password: String, saltBase64: String): String {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val factory = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        } catch (_: Exception) {
            // Android 7.0/7.1 (API 24-25) only ships PBKDF2WithHmacSHA1
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        }
        val hash = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }

    fun generateSalt(): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun verifyPassword(password: String, saltBase64: String, expectedHash: String): Boolean {
        return try {
            val computed = Base64.decode(hashPassword(password, saltBase64), Base64.NO_WRAP)
            val expected = Base64.decode(expectedHash, Base64.NO_WRAP)
            MessageDigest.isEqual(computed, expected)
        } catch (_: Exception) {
            false
        }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateQrVerificationCode(ticketId: String, drawId: String, number: String, amount: Double): String {
        val payload = "PR1|$ticketId|$drawId|$number|$amount"
        val sig = sha256Hex(payload).take(12).uppercase()
        return "PR1-${ticketId.take(6).uppercase()}-$sig"
    }
}

class CryptoVault(private val context: Context) {
    private val keyAlias = "prueba2_e2ee_master_aes_key"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            "E2EE:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            "E2EE_FALLBACK:" + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }
    }

    fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        return try {
            when {
                cipherText.startsWith("E2EE:") -> {
                    val combined = Base64.decode(cipherText.removePrefix("E2EE:"), Base64.NO_WRAP)
                    val iv = combined.copyOfRange(0, 12)
                    val encrypted = combined.copyOfRange(12, combined.size)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                    String(cipher.doFinal(encrypted), Charsets.UTF_8)
                }
                cipherText.startsWith("E2EE_FALLBACK:") -> {
                    String(Base64.decode(cipherText.removePrefix("E2EE_FALLBACK:"), Base64.NO_WRAP), Charsets.UTF_8)
                }
                else -> cipherText
            }
        } catch (_: Exception) {
            "[Cifrado E2EE]"
        }
    }

    fun getBoundDeviceId(): String {
        val prefs = context.getSharedPreferences("prueba2_device_identity", Context.MODE_PRIVATE)
        val existing = prefs.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = if (androidId.isNotBlank()) androidId else UUID.randomUUID().toString()
        val generated = "PR1-DEV-" + SecurityConstants.sha256Hex(raw).take(10).uppercase()
        prefs.edit().putString("device_id", generated).apply()
        return generated
    }
}

object BiometricAuthHelper {
    fun promptBiometric(
        context: Context,
        title: String = "Autenticación Biométrica Facial",
        subtitle: String = "Verifique su identidad para acceder a Proyecto Rifa",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometría nativa requiere Android 9 (API 28) o superior.")
            return
        }
        try {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton(
                    "Cancelar",
                    context.mainExecutor
                ) { _, _ -> onError("Autenticación biométrica cancelada.") }
                .build()

            prompt.authenticate(
                CancellationSignal(),
                context.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString() ?: "Error de autenticación biométrica.")
                    }

                    override fun onAuthenticationFailed() {
                        onError("Biometría no reconocida. Intente nuevamente.")
                    }
                }
            )
        } catch (e: Exception) {
            onError("No hay biometría facial/dactilar configurada en este dispositivo.")
        }
    }
}
