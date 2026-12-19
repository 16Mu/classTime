package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ShiguangSessionBinding(
    val schoolId: String,
    val schoolName: String,
    val adapterId: String,
    val adapterName: String,
    val scriptPath: String,
    val loginUrl: String,
    val pageUrl: String,
    val scheduleId: Long,
    val sourceCourseIds: Map<String, Long> = emptyMap(),
    val promptAnswers: List<ShiguangPromptAnswer>? = null,
    val credentials: ShiguangLoginCredentials? = null
)

internal data class ShiguangLoginCredentials(val username: String, val password: String)

@Singleton
internal class ShiguangSessionStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(File(context.noBackupFilesDir, FILE_NAME))
    private val mutex = Mutex()
    private val gson = Gson()
    private val _binding = MutableStateFlow<ShiguangSessionBinding?>(null)
    val binding = _binding.asStateFlow()

    suspend fun load(): ShiguangSessionBinding? = withContext(Dispatchers.IO) {
        mutex.withLock {
            readBinding().also { _binding.value = it }
        }
    }

    suspend fun save(binding: ShiguangSessionBinding) = withContext(Dispatchers.IO) {
        mutex.withLock {
            writeBinding(binding)
        }
    }

    /** 同步结果和账号编辑均合并到当前绑定，避免覆盖同步期间保存的登录信息。 */
    suspend fun update(
        expected: ShiguangSessionBinding,
        transform: (ShiguangSessionBinding) -> ShiguangSessionBinding
    ): ShiguangSessionBinding = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = readBinding()
            require(current != null && current.schoolId == expected.schoolId &&
                current.adapterId == expected.adapterId && current.scheduleId == expected.scheduleId) {
                "教务绑定已变更，请重新打开当前绑定"
            }
            transform(current).also(::writeBinding)
        }
    }

    private fun writeBinding(binding: ShiguangSessionBinding) {
        val plain = gson.toJson(binding).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getKey())
        cipher.updateAAD(AAD)
        val encrypted = cipher.doFinal(plain)
        require(encrypted.size <= MAX_ENCRYPTED_BYTES) { "教务绑定信息过大，请减少导入选项后重试" }
        val output = file.startWrite()
        try {
            DataOutputStream(output).apply {
                writeInt(FORMAT_VERSION)
                writeInt(cipher.iv.size)
                write(cipher.iv)
                writeInt(encrypted.size)
                write(encrypted)
                flush()
            }
            file.finishWrite(output)
            _binding.value = binding
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.delete()
            KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null); deleteEntry(KEY_ALIAS) }
            _binding.value = null
        }
    }

    /** 清理指定学校/适配器在 WebView 中独立隔离的 Cookie 与本地存储。 */
    suspend fun clearWebSession(binding: ShiguangSessionBinding) {
        ShiguangWebSessionIsolation.clearSession(appContext, binding.schoolId, binding.adapterId)
    }

    private fun readBinding(): ShiguangSessionBinding? {
        if (!file.baseFile.exists()) return null
        DataInputStream(file.openRead()).use { input ->
            require(input.readInt() == FORMAT_VERSION) { "本地教务会话版本不受支持" }
            val ivSize = input.readInt()
            require(ivSize in 12..16) { "本地教务会话数据无效" }
            val iv = ByteArray(ivSize).also(input::readFully)
            val encryptedSize = input.readInt()
            require(encryptedSize in 1..MAX_ENCRYPTED_BYTES) { "本地教务会话数据无效" }
            val encrypted = ByteArray(encryptedSize).also(input::readFully)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, iv))
            cipher.updateAAD(AAD)
            return gson.fromJson(cipher.doFinal(encrypted).toString(Charsets.UTF_8), ShiguangSessionBinding::class.java)
        }
    }

    private fun getKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
            init(KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build())
            generateKey()
        }
    }

    private companion object {
        const val FILE_NAME = "shiguang-session.enc"
        const val KEY_ALIAS = "classtime_shiguang_session_v1"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION = 1
        const val MAX_ENCRYPTED_BYTES = 2 * 1024 * 1024
        val AAD = "classtime-shiguang-session-v1".toByteArray(Charsets.UTF_8)
    }
}
