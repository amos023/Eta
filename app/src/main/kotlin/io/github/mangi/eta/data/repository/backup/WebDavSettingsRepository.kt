package io.github.mangi.eta.data.repository.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.github.mangi.eta.R
import io.github.mangi.eta.core.AppStrings
import io.github.mangi.eta.data.model.WebDavBackupConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** WebDAV 配置持久化：地址与账号存普通私有偏好，密码以 Keystore 密文保存。 */
internal object WebDavSettingsRepository {
    private const val PREFERENCES_NAME = "eta_webdav_backup"
    private const val KEY_CONFIG = "config_json"
    private const val KEY_PASSWORD = "password_cipher"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "eta_webdav_backup_password_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    private var appContext: Context? = null

    private val mutableConfig = MutableStateFlow(WebDavBackupConfig())
    val config: StateFlow<WebDavBackupConfig> = mutableConfig.asStateFlow()

    @Synchronized
    fun load(context: Context): WebDavBackupConfig {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val parsed = prefs.getString(KEY_CONFIG, null)?.let {
            runCatching { json.decodeFromString(WebDavBackupConfig.serializer(), it) }.getOrNull()
        } ?: WebDavBackupConfig()
        mutableConfig.value = parsed
        return parsed
    }

    fun current(context: Context): WebDavBackupConfig =
        load(context).let { mutableConfig.value }

    @Synchronized
    fun save(context: Context, config: WebDavBackupConfig, password: String?) {
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val cleaned = config.copy(
            baseUrl = config.baseUrl.trim(),
            username = config.username.trim(),
            remoteDirectory = config.remoteDirectory.trim().trim('/').ifBlank { "eta-backup" },
        )
        check(
            prefs.edit().putString(KEY_CONFIG, json.encodeToString(cleaned)).commit(),
        ) { AppStrings.get(R.string.webdav_err_save_config, "保存 WebDAV 配置失败") }
        if (password != null) {
            if (password.isEmpty()) {
                prefs.edit().remove(KEY_PASSWORD).commit()
            } else {
                encryptAndStore(prefs.edit(), password)
            }
        }
        mutableConfig.value = cleaned
    }

    @Synchronized
    fun password(context: Context): String {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val encoded = prefs.getString(KEY_PASSWORD, null) ?: return ""
        return runCatching {
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            require(payload.size > GCM_IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, payload, 0, GCM_IV_BYTES))
            cipher.doFinal(payload, GCM_IV_BYTES, payload.size - GCM_IV_BYTES).toString(Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun encryptAndStore(editor: android.content.SharedPreferences.Editor, plaintext: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        check(editor.putString(KEY_PASSWORD, Base64.encodeToString(payload, Base64.NO_WRAP)).commit()) {
            AppStrings.get(R.string.webdav_err_save_config, "保存 WebDAV 配置失败")
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }
}
