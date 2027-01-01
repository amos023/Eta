package io.github.mangi.eta.data.model

import kotlinx.serialization.Serializable

/** WebDAV 备份配置。密码通过 Android Keystore 加密存储，不落明文。 */
@Serializable
internal data class WebDavBackupConfig(
    val baseUrl: String = "",
    val username: String = "",
    /** 相对于 WebDAV 根目录（或用户指定根 URL）的目录，默认 eta-backup。 */
    val remoteDirectory: String = "eta-backup",
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val normalizedDirectory: String
        get() = remoteDirectory.trim().trim('/').ifBlank { "eta-backup" }

    val isComplete: Boolean
        get() {
            val url = normalizedBaseUrl
            return (url.startsWith("https://", ignoreCase = true) ||
                url.startsWith("http://", ignoreCase = true)) && url.length > "https://".length
        }

    /** 目录 URL（带尾斜杠），用于 MKCOL / PROPFIND。 */
    val directoryUrl: String
        get() = "$normalizedBaseUrl/$normalizedDirectory/"

    /** 远端文件完整 URL。文件名只允许安全字符（时间戳与 sha），不做额外转义。 */
    fun fileUrl(fileName: String): String = "$directoryUrl$fileName"
}
