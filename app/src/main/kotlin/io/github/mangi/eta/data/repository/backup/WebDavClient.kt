package io.github.mangi.eta.data.repository.backup

import io.github.mangi.eta.R
import io.github.mangi.eta.core.AppStrings
import io.github.mangi.eta.data.model.WebDavBackupConfig
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal data class WebDavRemoteFile(
    val name: String,
    val size: Long,
)

internal class WebDavException(message: String) : IllegalStateException(message)

/**
 * 基于 OkHttp 的轻量 WebDAV 客户端：支持测试连接、逐级创建目录、上传、列出与下载备份文件。
 * 备份文件以原始 JSON 字节流写入，下载到本地临时文件后交给备份导入流程。
 */
internal object WebDavClient {
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 60L
    private const val WRITE_TIMEOUT_SECONDS = 120L
    private const val MAX_DOWNLOAD_BYTES = EtaBackupJsonStreams.MAX_BACKUP_BYTES

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** 测试服务器连通性与凭据：先确保远端目录存在，再 PROPFIND 深度 0 查询。 */
    suspend fun testConnection(config: WebDavBackupConfig, password: String) {
        withContext(Dispatchers.IO) {
            ensureReady(config)
            ensureDirectory(config, password)
            propfind(config, password, config.directoryUrl, depth = "0")
        }
    }

    suspend fun upload(
        config: WebDavBackupConfig,
        password: String,
        fileName: String,
        bytes: ByteArray,
    ) {
        withContext(Dispatchers.IO) {
            ensureReady(config)
            ensureDirectory(config, password)
            val body = bytes.toRequestBody("application/json".toMediaType())
            val request = baseRequest(config, password)
                .url(config.fileUrl(fileName))
                .put(body)
                .header("Content-Type", "application/json; charset=utf-8")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw httpFailure(response.code)
            }
        }
    }

    suspend fun list(config: WebDavBackupConfig, password: String): List<WebDavRemoteFile> {
        return withContext(Dispatchers.IO) {
            ensureReady(config)
            ensureDirectory(config, password)
            propfind(config, password, config.directoryUrl, depth = "1")
        }
    }

    /** 下载远端文件到本地临时文件，带大小上限与取消检查。 */
    suspend fun downloadToFile(
        config: WebDavBackupConfig,
        password: String,
        fileName: String,
        target: File,
    ) {
        withContext(Dispatchers.IO) {
            ensureReady(config)
            val request = baseRequest(config, password)
                .url(config.fileUrl(fileName))
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw httpFailure(response.code)
                val body = response.body ?: throw WebDavException(
                    AppStrings.get(R.string.webdav_err_empty_response, "服务器返回了空内容"),
                )
                val contentLength = body.contentLength()
                if (contentLength > MAX_DOWNLOAD_BYTES) throw sizeLimitFailure()
                body.byteStream().use { input ->
                    writeLimited(input, target)
                }
            }
        }
    }

    private fun writeLimited(input: InputStream, target: File) {
        var total = 0L
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_DOWNLOAD_BYTES) throw sizeLimitFailure()
                output.write(buffer, 0, count)
            }
            output.flush()
        }
    }

    /** 逐段 MKCOL 创建 remoteDirectory（例如 eta-backup 或 backups/eta）。 */
    private fun ensureDirectory(config: WebDavBackupConfig, password: String) {
        val segments = config.normalizedDirectory.split('/').filter { it.isNotBlank() }
        var current = config.normalizedBaseUrl
        for (segment in segments) {
            current = "$current/$segment"
            val url = "$current/"
            val request = baseRequest(config, password).url(url).method("MKCOL", null).build()
            client.newCall(request).execute().use { response ->
                // 201 Created：创建成功；405 Method Not Allowed：目录已存在（WebDAV 标准行为）
                if (response.code !in setOf(200, 201, 202, 405, 409)) {
                    throw httpFailure(response.code)
                }
            }
        }
    }

    private fun propfind(
        config: WebDavBackupConfig,
        password: String,
        url: String,
        depth: String,
    ): List<WebDavRemoteFile> {
        val xml = """<?xml version="1.0" encoding="utf-8"?><propfind xmlns="DAV:"><prop><displayname/><getcontentlength/><resourcetype/></prop></propfind>"""
            .toRequestBody("application/xml; charset=utf-8".toMediaType())
        val request = baseRequest(config, password)
            .url(url)
            .header("Depth", depth)
            .method("PROPFIND", xml)
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code !in setOf(200, 207)) throw httpFailure(response.code)
            val text = response.body?.string().orEmpty()
            return parsePropfind(text)
        }
    }

    /** 解析多状态响应中的 displayname 与 getcontentlength；跳过集合目录自身与非 .json 文件。 */
    private fun parsePropfind(xml: String): List<WebDavRemoteFile> {
        val results = mutableListOf<WebDavRemoteFile>()
        val responseRegex = Regex("<(?:[A-Za-z0-9_]+:)?response\\b[^>]*>([\\s\\S]*?)</(?:[A-Za-z0-9_]+:)?response>")
        fun innerTag(block: String, tag: String): String? =
            Regex("<(?:[A-Za-z0-9_]+:)?$tag\\b[^>]*>([\\s\\S]*?)</(?:[A-Za-z0-9_]+:)?$tag>")
                .find(block)?.groupValues?.get(1)?.trim()
        for (match in responseRegex.findAll(xml)) {
            val block = match.groupValues[1]
            if (Regex("<(?:[A-Za-z0-9_]+:)?collection\\b").containsMatchIn(block)) continue
            val href = innerTag(block, "href").orEmpty()
            val name = innerTag(block, "displayname").orEmpty()
                .ifBlank { href.trimEnd('/').substringAfterLast('/') }
            if (name.isBlank() || !name.endsWith(".json", ignoreCase = true)) continue
            val size = innerTag(block, "getcontentlength")?.toLongOrNull() ?: 0L
            results += WebDavRemoteFile(unescapeXml(name), size)
        }
        return results.distinctBy { it.name }.sortedByDescending { it.name }
    }

    private fun unescapeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun baseRequest(config: WebDavBackupConfig, password: String): Request.Builder {
        val builder = Request.Builder()
        if (config.username.isNotEmpty()) {
            builder.header("Authorization", Credentials.basic(config.username, password))
        }
        return builder
    }

    private fun ensureReady(config: WebDavBackupConfig) {
        if (!config.isComplete) {
            throw WebDavException(
                AppStrings.get(R.string.webdav_err_invalid_url, "请填写有效的 WebDAV 地址（以 http:// 或 https:// 开头）"),
            )
        }
    }

    private fun httpFailure(code: Int): WebDavException {
        val reason = when (code) {
            401 -> AppStrings.get(R.string.webdav_err_unauthorized, "认证失败：请检查用户名或密码")
            403 -> AppStrings.get(R.string.webdav_err_forbidden, "没有权限访问该目录：请检查账号权限或目标目录")
            404 -> AppStrings.get(R.string.webdav_err_not_found, "未找到远端路径（404），请确认 WebDAV 根地址是否正确")
            else -> AppStrings.get(R.string.webdav_err_http, "WebDAV 请求失败（HTTP %1\$d）", code)
        }
        return WebDavException(reason)
    }

    private fun sizeLimitFailure(): WebDavException = WebDavException(
        AppStrings.get(R.string.backup_err_size_limit_mib, "备份文件超过 %1\$d MiB 限制", 512),
    )
}
