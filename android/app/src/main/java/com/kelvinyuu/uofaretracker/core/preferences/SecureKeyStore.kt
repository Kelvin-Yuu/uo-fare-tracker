package com.kelvinyuu.uofaretracker.core.preferences

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Encrypted local store for optional user-supplied API keys (e.g. SerpApi, SearchApi, Travelpayouts,
 * AI poster parser key, flight status API key).
 *
 * Uses Android Keystore AES-256-GCM encryption backed by a private [SharedPreferences] file on
 * Android devices, with a clean JVM-safe in-memory factory for unit testing.
 *
 * Annotated with [@Singleton] and [@Inject] so Hilt provides it directly without duplicate
 * `@Provides` bindings.
 */
@Singleton
class SecureKeyStore internal constructor(
    private val backing: KeyValueBacking,
    private val cipherEngine: SecretCipherEngine,
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        backing = SharedPreferencesBacking(
            context.getSharedPreferences(PREFS_FILE_NAME, Context.MODE_PRIVATE),
        ),
        cipherEngine = AndroidKeyStoreAesGcmEngine(KEY_ALIAS),
    )

    fun putSecret(key: String, value: String?) {
        val normalizedKey = key.trim()
        if (normalizedKey.isEmpty()) return
        if (value.isNullOrBlank()) {
            backing.remove(normalizedKey)
            return
        }
        val encrypted = cipherEngine.encrypt(value.trim())
        backing.put(normalizedKey, encrypted)
    }

    fun getSecret(key: String): String? {
        val normalizedKey = key.trim()
        if (normalizedKey.isEmpty()) return null
        val encoded = backing.get(normalizedKey) ?: return null
        return runCatching {
            cipherEngine.decrypt(encoded)
        }.getOrNull()
    }

    fun hasSecret(key: String): Boolean = !getSecret(key).isNullOrBlank()

    fun removeSecret(key: String) {
        val normalizedKey = key.trim()
        if (normalizedKey.isNotEmpty()) {
            backing.remove(normalizedKey)
        }
    }

    fun clearAll() {
        backing.clear()
    }

    internal interface KeyValueBacking {
        fun get(key: String): String?
        fun put(key: String, value: String)
        fun remove(key: String)
        fun clear()
    }

    internal interface SecretCipherEngine {
        fun encrypt(plainText: String): String
        fun decrypt(encodedPayload: String): String
    }

    private class SharedPreferencesBacking(
        private val prefs: SharedPreferences,
    ) : KeyValueBacking {
        override fun get(key: String): String? = prefs.getString(key, null)

        override fun put(key: String, value: String) {
            prefs.edit().putString(key, value).apply()
        }

        override fun remove(key: String) {
            prefs.edit().remove(key).apply()
        }

        override fun clear() {
            prefs.edit().clear().apply()
        }
    }

    private class InMemoryBacking : KeyValueBacking {
        private val map = ConcurrentHashMap<String, String>()
        override fun get(key: String): String? = map[key]
        override fun put(key: String, value: String) {
            map[key] = value
        }
        override fun remove(key: String) {
            map.remove(key)
        }
        override fun clear() {
            map.clear()
        }
    }

    private class AndroidKeyStoreAesGcmEngine(
        private val alias: String,
    ) : SecretCipherEngine {

        private val fallbackKey: SecretKey by lazy { generateJvmAesKey() }

        private fun getOrCreateKey(): SecretKey {
            return runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = keyStore.getKey(alias, null) as? SecretKey
                if (existing != null) {
                    existing
                } else {
                    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                    val spec = KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(AES_KEY_SIZE_BITS)
                        .build()
                    keyGen.init(spec)
                    keyGen.generateKey()
                }
            }.getOrElse {
                fallbackKey
            }
        }

        override fun encrypt(plainText: String): String = encryptWithAesGcm(getOrCreateKey(), plainText)

        override fun decrypt(encodedPayload: String): String = decryptWithAesGcm(getOrCreateKey(), encodedPayload)
    }

    private class JvmAesGcmEngine(
        private val secretKey: SecretKey = generateJvmAesKey(),
    ) : SecretCipherEngine {
        override fun encrypt(plainText: String): String = encryptWithAesGcm(secretKey, plainText)
        override fun decrypt(encodedPayload: String): String = decryptWithAesGcm(secretKey, encodedPayload)
    }

    companion object {
        private const val PREFS_FILE_NAME = "uo_secure_keys"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "uo_fare_tracker_master_key_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val PAYLOAD_VERSION_PREFIX = "v1"

        const val KEY_SERP_API = "serp_api_key"
        const val KEY_SEARCH_API = "search_api_key"
        const val KEY_TRAVELPAYOUTS = "travelpayouts_token"
        const val KEY_AI_API_KEY = "ai_api_key"
        const val KEY_AI_BASE_URL = "ai_base_url"
        const val KEY_AI_MODEL = "ai_model_name"
        const val KEY_FLIGHT_STATUS_API = "flight_status_api_key"
        const val KEY_CUSTOM_FARE_ENDPOINT = "custom_fare_endpoint"
        const val KEY_CLOUD_BASE_URL = "cloud_base_url"
        const val KEY_CLOUD_BEARER_TOKEN = "cloud_bearer_token"

        /**
         * Creates an isolated in-memory [SecureKeyStore] backed by real JVM AES-256-GCM encryption
         * for unit testing without requiring Android Keystore.
         */
        fun createInMemoryForTest(): SecureKeyStore {
            return SecureKeyStore(
                backing = InMemoryBacking(),
                cipherEngine = JvmAesGcmEngine(),
            )
        }

        private fun generateJvmAesKey(): SecretKey {
            val keyGenerator = KeyGenerator.getInstance("AES")
            keyGenerator.init(AES_KEY_SIZE_BITS)
            return keyGenerator.generateKey()
        }

        private fun encryptWithAesGcm(key: SecretKey, plainText: String): String {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val encoder = Base64.getEncoder()
            return "$PAYLOAD_VERSION_PREFIX:${encoder.encodeToString(iv)}:${encoder.encodeToString(cipherBytes)}"
        }

        private fun decryptWithAesGcm(key: SecretKey, encodedPayload: String): String {
            val parts = encodedPayload.split(':')
            require(parts.size == 3 && parts[0] == PAYLOAD_VERSION_PREFIX) {
                "Unsupported encrypted secret payload format"
            }
            val decoder = Base64.getDecoder()
            val iv = decoder.decode(parts[1])
            val cipherBytes = decoder.decode(parts[2])
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            return String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }
    }
}
