package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.AiProvider
import com.example.data.model.AiProviderConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.vaultDataStore by preferencesDataStore(name = "rea_secure_vault")

class KeyStoreVault(private val context: Context) {

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "rea_studio_aes_master_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val ACTIVE_PROVIDER_KEY = stringPreferencesKey("active_ai_provider")
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encrypt(plainText: String): String {
    if (plainText.isEmpty()) return ""
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
    val iv = cipher.iv
    val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
    val combined = ByteArray(1 + iv.size + encrypted.size)
    combined[0] = iv.size.toByte()
    System.arraycopy(iv, 0, combined, 1, iv.size)
    System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
    return Base64.encodeToString(combined, Base64.NO_WRAP)
  }

  private fun decrypt(cipherText: String): String {
    if (cipherText.isEmpty()) return ""
    return try {
      val combined = Base64.decode(cipherText, Base64.NO_WRAP)
      val ivSize = combined[0].toInt() and 0xFF
      val iv = combined.copyOfRange(1, 1 + ivSize)
      val payload = combined.copyOfRange(1 + ivSize, combined.size)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
      String(cipher.doFinal(payload), Charsets.UTF_8)
    } catch (_: Exception) {
      ""
    }
  }

  private fun apiKeyPref(provider: AiProvider) = stringPreferencesKey("enc_key_${provider.name}")
  private fun modelPref(provider: AiProvider) = stringPreferencesKey("model_${provider.name}")
  private fun baseUrlPref(provider: AiProvider) = stringPreferencesKey("url_${provider.name}")
  private fun keystorePassPref(keyId: Long) = stringPreferencesKey("enc_kspass_$keyId")

  val activeProviderFlow: Flow<AiProvider> = context.vaultDataStore.data.map { prefs ->
    val raw = prefs[ACTIVE_PROVIDER_KEY]
    AiProvider.entries.firstOrNull { it.name == raw } ?: AiProvider.GEMINI
  }

  private fun defaultEnvKey(provider: AiProvider): String {
    if (provider != AiProvider.GEMINI) return ""
    val envKey = BuildConfig.GEMINI_API_KEY.trim()
    return if (envKey.isNotEmpty() && envKey != "MY_GEMINI_API_KEY") envKey else ""
  }

  val allConfigsFlow: Flow<Map<AiProvider, AiProviderConfig>> = context.vaultDataStore.data.map { prefs ->
    AiProvider.entries.associateWith { provider ->
      val storedKey = decrypt(prefs[apiKeyPref(provider)].orEmpty())
      val key = storedKey.ifBlank { defaultEnvKey(provider) }
      val model = prefs[modelPref(provider)]?.takeIf { it.isNotBlank() } ?: provider.defaultModel
      val url = prefs[baseUrlPref(provider)]?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
      AiProviderConfig(
        provider = provider,
        apiKey = key,
        model = model,
        baseUrl = url,
        isConfigured = key.isNotBlank(),
      )
    }
  }

  suspend fun setActiveProvider(provider: AiProvider) {
    context.vaultDataStore.edit { it[ACTIVE_PROVIDER_KEY] = provider.name }
  }

  suspend fun saveProviderConfig(
    provider: AiProvider,
    apiKey: String,
    model: String,
    baseUrl: String,
  ) {
    context.vaultDataStore.edit { prefs ->
      prefs[apiKeyPref(provider)] = encrypt(apiKey.trim())
      prefs[modelPref(provider)] = model.trim().ifBlank { provider.defaultModel }
      prefs[baseUrlPref(provider)] = baseUrl.trim().ifBlank { provider.defaultBaseUrl }
    }
  }

  suspend fun clearProviderKey(provider: AiProvider) {
    context.vaultDataStore.edit { prefs ->
      prefs.remove(apiKeyPref(provider))
    }
  }

  suspend fun getProviderConfig(provider: AiProvider): AiProviderConfig {
    return allConfigsFlow.first()[provider] ?: AiProviderConfig(provider)
  }

  suspend fun saveKeystoreCredentials(keyId: Long, storePassword: String, keyPassword: String) {
    context.vaultDataStore.edit { prefs ->
      prefs[keystorePassPref(keyId)] = encrypt("$storePassword\n$keyPassword")
    }
  }

  suspend fun getKeystoreCredentials(keyId: Long): Pair<String, String>? {
    val raw = context.vaultDataStore.data.first()[keystorePassPref(keyId)].orEmpty()
    val decrypted = decrypt(raw)
    if (decrypted.isEmpty()) return null
    val parts = decrypted.split("\n", limit = 2)
    return parts.getOrElse(0) { "" } to parts.getOrElse(1) { parts.getOrElse(0) { "" } }
  }
}
