package io.github.mangi.eta.agent.roleplay

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal data class GlobalWorldbook(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val book: JsonObject,
)

/**
 * 独立的世界书仓库：不依附于某张角色卡，开启后注入到所有角色扮演会话。
 * 以 filesDir/worldbooks/<id>.json 持久化，原子替换写入，不依赖数据库升级。
 */
internal object GlobalWorldbookRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val mutableBooks = MutableStateFlow<List<GlobalWorldbook>>(emptyList())
    val books: StateFlow<List<GlobalWorldbook>> = mutableBooks.asStateFlow()

    private fun directory(context: Context): File =
        File(context.applicationContext.filesDir, "worldbooks")

    private fun fileFor(context: Context, id: String): File =
        File(directory(context), "$id.json")

    private fun wrapperCard(book: JsonObject): CharacterCard =
        CharacterCard(JsonObject(mapOf("data" to JsonObject(mapOf("character_book" to book)))))

    fun GlobalWorldbook.toDraft(): CharacterBookDraft =
        CharacterWorldbookDraftCodec.read(wrapperCard(book)).let { draft ->
            if (draft.name.isBlank()) draft.copy(name = name) else draft
        }

    fun buildBookJson(baseBook: JsonObject, draft: CharacterBookDraft, name: String): JsonObject =
        CharacterWorldbookDraftCodec.write(wrapperCard(baseBook), draft.copy(name = name)).characterBook
            ?: baseBook

    suspend fun reload(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock { mutableBooks.value = readAllLocked(context) }
    }

    private suspend fun ensureLoadedLocked(context: Context) {
        if (mutableBooks.value.isEmpty()) {
            mutableBooks.value = readAllLocked(context)
        }
    }

    private fun readAllLocked(context: Context): List<GlobalWorldbook> {
        val dir = directory(context)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            .orEmpty()
            .mapNotNull { file -> runCatching { parseStored(json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject) }.getOrNull() }
            .sortedByDescending { it.updatedAt }
    }

    private fun parseStored(obj: JsonObject): GlobalWorldbook? {
        val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
        val createdAt = (obj["createdAt"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
        val updatedAt = (obj["updatedAt"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: createdAt
        val book = obj["book"] as? JsonObject ?: return null
        return GlobalWorldbook(id, name, enabled, createdAt, updatedAt, book)
    }

    private fun writeFile(context: Context, item: GlobalWorldbook) {
        val dir = directory(context).apply { if (!exists()) mkdirs() }
        val target = File(dir, "${item.id}.json")
        val temp = File(dir, "${item.id}.json.tmp")
        val obj = buildJsonObject {
            put("id", item.id)
            put("name", item.name)
            put("enabled", item.enabled)
            put("createdAt", item.createdAt)
            put("updatedAt", item.updatedAt)
            put("book", item.book)
        }
        temp.writeText(obj.toString(), Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(obj.toString(), Charsets.UTF_8)
            temp.delete()
        }
    }

    suspend fun create(context: Context): GlobalWorldbook = mutex.withLock {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        val name = ""
        val draft = CharacterBookDraft(name = name)
        val book = CharacterWorldbookDraftCodec.write(wrapperCard(draft.raw), draft).characterBook
            ?: JsonObject(emptyMap())
        val item = GlobalWorldbook(id, name, true, now, now, book)
        withContext(Dispatchers.IO) {
            writeFile(context, item)
            mutableBooks.value = (listOf(item) + mutableBooks.value).distinctBy { it.id }
        }
        item
    }

    suspend fun save(context: Context, item: GlobalWorldbook): Unit = mutex.withLock {
        withContext(Dispatchers.IO) {
            writeFile(context, item)
            val list = mutableBooks.value.filterNot { it.id == item.id }
            mutableBooks.value = (listOf(item) + list).sortedByDescending { it.updatedAt }
        }
    }

    suspend fun setEnabled(context: Context, id: String, enabled: Boolean) {
        val current = mutableBooks.value.firstOrNull { it.id == id } ?: return
        save(context, current.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
    }

    suspend fun delete(context: Context, id: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            fileFor(context, id).delete()
            mutableBooks.value = mutableBooks.value.filterNot { it.id == id }
        }
    }

    suspend fun loadEnabled(context: Context): List<GlobalWorldbook> = mutex.withLock {
        ensureLoadedLocked(context)
        mutableBooks.value.filter { it.enabled }
    }

    /** 从世界书 JSON、角色卡 JSON 或带内嵌世界书的角色卡 PNG 导入，返回新增本数。 */
    suspend fun importFromBytes(context: Context, bytes: ByteArray): Int = mutex.withLock {
        val extracted: List<Pair<String, JsonObject>> = withContext(Dispatchers.IO) {
            if (CharacterCardPng.isPng(bytes)) {
                val card = CharacterCardPng.read(bytes)
                val book = card.characterBook
                    ?: throw IllegalArgumentException("这张角色卡没有内嵌世界书")
                val name = card.name.trim().let { if (it.isEmpty()) "" else "$it 世界书" }
                listOf(name to normalizeBook(book, name))
            } else {
                val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
                val root = json.parseToJsonElement(text)
                when (root) {
                    is JsonArray -> root.mapIndexedNotNull { index, element ->
                        (element as? JsonObject)?.let { extractFromObject(it, "导入的世界书 ${index + 1}") }
                    }
                    is JsonObject -> listOfNotNull(extractFromObject(root, "导入的世界书"))
                    else -> throw IllegalArgumentException("JSON 格式不正确")
                }
            }
        }
        if (extracted.isEmpty()) throw IllegalArgumentException("文件中未找到可导入的世界书")
        val now = System.currentTimeMillis()
        val created = extracted.mapIndexed { index, (name, book) ->
            val id = UUID.randomUUID().toString().replace("-", "").take(16)
            GlobalWorldbook(id, name, true, now + index, now + index, book)
        }
        withContext(Dispatchers.IO) {
            created.forEach { writeFile(context, it) }
            mutableBooks.value = (created.asReversed() + mutableBooks.value).sortedByDescending { it.updatedAt }
        }
        created.size
    }

    private fun extractFromObject(obj: JsonObject, fallbackName: String): Pair<String, JsonObject>? {
        // 本仓库自身的导出结构：{"book": ..., "name": ...}
        (obj["book"] as? JsonObject)?.let { inner ->
            val name = str(obj["name"]).ifBlank { str(inner["name"]).ifBlank { fallbackName } }
            return name to normalizeBook(inner, name)
        }
        val dataObj = obj["data"] as? JsonObject
        val embedded = (dataObj?.get("character_book") as? JsonObject)
            ?: (obj["character_book"] as? JsonObject)
        if (embedded != null) {
            val cardName = str(dataObj?.get("name")).ifBlank { str(obj["name"]) }
            val bookName = str(embedded["name"]).ifBlank {
                if (cardName.isNotBlank()) "$cardName 世界书" else fallbackName
            }
            return bookName to normalizeBook(embedded, bookName)
        }
        if (obj.containsKey("entries")) {
            val name = str(obj["name"]).ifBlank { str(obj["comment"]).ifBlank { fallbackName } }
            return name to normalizeBook(obj, name)
        }
        // 酒馆独立世界书有时顶层只有 entries 的映射；或者仅含单个 entry 的对象不在支持范围内。
        return null
    }

    private fun normalizeBook(raw: JsonObject, fallbackName: String): JsonObject {
        val name = str(raw["name"]).ifBlank { fallbackName }
        val rawEntries = when (val entries = raw["entries"]) {
            is JsonArray -> entries.mapNotNull { it as? JsonObject }
            is JsonObject -> entries.entries
                .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                .mapNotNull { it.value as? JsonObject }
            else -> emptyList()
        }
        val normalizedEntries = JsonArray(rawEntries.mapIndexed { index, entry -> normalizeEntry(entry, index) })
        val result = raw.toMutableMap().apply {
            put("name", JsonPrimitive(name))
            put("entries", normalizedEntries)
            put("extensions", JsonObject(emptyMap()))
        }
        // 角色卡级 extra 字段不应混进书根；extensions 置空不影响条目内 extensions。
        result.remove("entries_map")
        return JsonObject(result)
    }

    private fun normalizeEntry(entry: JsonObject, index: Int): JsonObject {
        val title = str(entry["name"]).ifBlank { str(entry["comment"]) }
        val keys = stringsOf(entry["keys"] ?: entry["primary_keys"] ?: entry["key"])
        val secondary = stringsOf(entry["secondary_keys"])
        val enabled = (entry["enabled"] as? JsonPrimitive)?.booleanOrNull
            ?: !((entry["disable"] as? JsonPrimitive)?.booleanOrNull ?: false)
        val rawExt = (entry["extensions"] as? JsonObject) ?: JsonObject(emptyMap())
        val posNum = (entry["position"] as? JsonPrimitive)?.intOrNull
        val storedPos = (rawExt["position"] as? JsonPrimitive)?.intOrNull ?: posNum
        val isDepth = storedPos == 4
        val posStr = when {
            isDepth -> "at_depth"
            storedPos == 0 -> "before_char"
            storedPos == 1 -> "after_char"
            else -> str(entry["position"]).let {
                when (it) {
                    "before_char" -> "before_char"
                    "at_depth" -> "at_depth"
                    else -> "after_char"
                }
            }
        }
        val insertionOrder = (entry["insertion_order"] as? JsonPrimitive)?.intOrNull
            ?: (entry["order"] as? JsonPrimitive)?.intOrNull
            ?: index
        val ext = rawExt.toMutableMap().apply {
            put("position", JsonPrimitive(if (isDepth) 4 else if (posStr == "before_char") 0 else 1))
        }
        val result = entry.toMutableMap().apply {
            put("name", JsonPrimitive(title))
            if (!containsKey("comment")) put("comment", JsonPrimitive(title))
            put("keys", JsonArray(keys.map(::JsonPrimitive)))
            put("secondary_keys", JsonArray(secondary.map(::JsonPrimitive)))
            put("content", JsonPrimitive(str(entry["content"])))
            put("enabled", JsonPrimitive(enabled))
            put("constant", JsonPrimitive((entry["constant"] as? JsonPrimitive)?.booleanOrNull ?: false))
            put("selective", JsonPrimitive((entry["selective"] as? JsonPrimitive)?.booleanOrNull ?: false))
            put("insertion_order", JsonPrimitive(insertionOrder))
            put("position", JsonPrimitive(posStr))
            put("extensions", JsonObject(ext))
        }
        result.remove("disable")
        result.remove("order")
        return JsonObject(result)
    }

    private fun str(value: JsonElement?): String =
        (value as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun stringsOf(value: JsonElement?): List<String> = when (value) {
        is JsonArray -> value.mapNotNull { str(it).trim().takeIf(String::isNotEmpty) }
        is JsonPrimitive -> value.contentOrNull.orEmpty()
            .split(Regex("[,\\n，]"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        else -> emptyList()
    }
}
