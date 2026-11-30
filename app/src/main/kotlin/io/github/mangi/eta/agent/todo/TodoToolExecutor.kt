package io.github.mangi.eta.agent.todo

import android.content.Context
import io.github.mangi.eta.data.db.ConversationTodoEntity
import io.github.mangi.eta.data.db.EtaDatabase
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/** 待办清单的工具执行：默认只在当前会话里读写，工具参数可显式看全部。 */
internal class TodoToolExecutor(
    private val context: Context,
    private val conversationId: String,
    /** 本轮用户消息 id：待办记下它，清单里点一下就能跳回这句话。 */
    private val sourceMessageId: String = "",
) {
    fun execute(name: String, arguments: JSONObject): String? = when (name) {
        "todo_add" -> add(arguments)
        "todo_list" -> list(arguments)
        "todo_complete" -> mutate(arguments)
        else -> null
    }

    private fun add(args: JSONObject): String = runBlocking {
        val title = args.optString("title").trim()
        require(title.isNotEmpty()) { "待办标题不能为空" }
        val dao = EtaDatabase.get(context).conversationDao()
        val conversationName = (
            conversationId.takeIf(String::isNotBlank)
                ?.let { id -> dao.conversationTitle(id) }
            ).orEmpty()
        val entity = ConversationTodoEntity(
            id = "todo-" + UUID.randomUUID(),
            title = title.take(200),
            detail = args.optString("detail").trim().take(2_000),
            status = "open",
            conversationId = conversationId,
            conversationName = conversationName,
            sourceMessageId = args.optString("source_message_id").ifBlank { sourceMessageId },
            createdAt = System.currentTimeMillis(),
        )
        dao.upsertTodo(entity)
        JSONObject()
            .put("ok", true)
            .put("id", entity.id)
            .put("title", entity.title)
            .put("conversation", conversationName)
            .toString()
    }

    private fun list(args: JSONObject): String = runBlocking {
        val dao = EtaDatabase.get(context).conversationDao()
        val scope = args.optString("scope", "conversation")
        val includeDone = args.optBoolean("include_done", false)
        val rows = if (scope == "conversation" && conversationId.isNotBlank()) {
            dao.todosForConversation(conversationId)
        } else {
            dao.todos()
        }
        val items = JSONArray()
        rows.filter { includeDone || it.status != "done" }.forEach { todo ->
            items.put(
                JSONObject()
                    .put("id", todo.id)
                    .put("title", todo.title)
                    .put("detail", todo.detail)
                    .put("status", todo.status)
                    .put("conversation", todo.conversationName)
                    .put("created_at", todo.createdAt)
                    .put("completed_at", todo.completedAt),
            )
        }
        JSONObject().put("ok", true).put("count", items.length()).put("todos", items).toString()
    }

    private fun mutate(args: JSONObject): String = runBlocking {
        val id = args.optString("id").trim()
        require(id.isNotEmpty()) { "缺少待办 id" }
        val action = args.optString("action", "complete")
        val dao = EtaDatabase.get(context).conversationDao()
        when (action) {
            "complete" -> dao.completeTodo(id, System.currentTimeMillis())
            "reopen" -> dao.reopenTodo(id)
            "delete" -> dao.deleteTodo(id)
            else -> error("不支持的待办操作：$action")
        }
        JSONObject().put("ok", true).put("id", id).put("action", action).toString()
    }
}
