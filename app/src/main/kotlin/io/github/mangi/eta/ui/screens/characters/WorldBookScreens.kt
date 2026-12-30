package io.github.mangi.eta.ui.screens.characters

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.mangi.eta.R
import io.github.mangi.eta.agent.roleplay.CharacterBookDraft
import io.github.mangi.eta.agent.roleplay.CharacterBookEntryDraft
import io.github.mangi.eta.agent.roleplay.CharacterWorldbookSupport
import io.github.mangi.eta.agent.roleplay.GlobalWorldbook
import io.github.mangi.eta.agent.roleplay.GlobalWorldbookRepository
import io.github.mangi.eta.agent.roleplay.GlobalWorldbookRepository.buildBookJson
import io.github.mangi.eta.agent.roleplay.GlobalWorldbookRepository.toDraft
import io.github.mangi.eta.ui.components.ScaffoldPage
import io.github.mangi.eta.ui.navigation.AppRoute
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun WorldBooksScreen(onNavigate: (AppRoute) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val books by GlobalWorldbookRepository.books.collectAsStateWithLifecycle()

    val defaultName = stringResource(R.string.worldbook_default_name)
    val toastSummaryEnabled = stringResource(R.string.worldbook_status_enabled)
    val toastSummaryDisabled = stringResource(R.string.worldbook_status_disabled)

    LaunchedEffect(Unit) {
        GlobalWorldbookRepository.reload(context)
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalArgumentException("文件读取失败")
                    }
                    GlobalWorldbookRepository.importFromBytes(context, bytes)
                }.onSuccess { count ->
                    Toast.makeText(context, context.getString(R.string.worldbook_import_success, count), Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    val reason = err.message.orEmpty().ifBlank { err.javaClass.simpleName }
                    Toast.makeText(context, context.getString(R.string.worldbook_import_failed, reason), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    ScaffoldPage(
        title = stringResource(R.string.worldbook_title),
        onBack = onBack,
        modifier = Modifier.imePadding(),
    ) {
        item(key = "intro") {
            CharacterPageMessage(stringResource(R.string.worldbook_intro))
        }
        if (books.isEmpty()) {
            item(key = "empty") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = CharacterCardPadding)
                        .padding(bottom = 12.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.worldbook_empty_title),
                            style = MiuixTheme.textStyles.body1.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.worldbook_empty_summary),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        } else {
            item(key = "list") {
                Card(
                    modifier = Modifier
                        .padding(horizontal = CharacterCardPadding)
                        .padding(bottom = 12.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        books.forEach { book ->
                            key(book.id) {
                                BasicComponent(
                                    title = book.name.ifBlank { defaultName },
                                    summary = stringResource(
                                        R.string.worldbook_list_item_summary,
                                        if (book.enabled) toastSummaryEnabled else toastSummaryDisabled,
                                        book.toDraft().entries.size,
                                    ),
                                    onClick = { onNavigate(AppRoute.WorldBookDetail(book.id)) },
                                    endActions = {
                                        Switch(
                                            checked = book.enabled,
                                            onCheckedChange = { checked ->
                                                scope.launch { GlobalWorldbookRepository.setEnabled(context, book.id, checked) }
                                            },
                                            modifier = Modifier.align(Alignment.CenterVertically),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "actions") {
            Card(
                modifier = Modifier
                    .padding(horizontal = CharacterCardPadding)
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        text = stringResource(R.string.worldbook_create),
                        onClick = {
                            scope.launch {
                                val created = GlobalWorldbookRepository.create(context)
                                onNavigate(AppRoute.WorldBookDetail(created.id))
                            }
                        },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                    ArrowPreference(
                        title = stringResource(R.string.worldbook_import),
                        summary = stringResource(R.string.worldbook_import_summary),
                        onClick = {
                            importer.launch(arrayOf("application/json", "text/plain", "image/png", "application/octet-stream"))
                        },
                    )
                }
            }
        }
    }
}

private data class EntryHolder(val key: String, val entry: CharacterBookEntryDraft)

@Composable
internal fun WorldBookDetailScreen(bookId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var book by remember { mutableStateOf<GlobalWorldbook?>(null) }
    var baseDraft by remember { mutableStateOf<CharacterBookDraft?>(null) }
    var bookName by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }
    var holders by remember { mutableStateOf<List<EntryHolder>>(emptyList()) }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
        val semicolonSep = stringResource(R.string.character_list_separator_semicolon)
        val commaSep = stringResource(R.string.character_list_separator_comma)

    LaunchedEffect(bookId) {
        GlobalWorldbookRepository.reload(context)
        val loaded = GlobalWorldbookRepository.books.value.firstOrNull { it.id == bookId }
        if (loaded != null && book == null) {
            val d = loaded.toDraft()
            book = loaded
            baseDraft = d
            bookName = d.name
            enabled = loaded.enabled
            val hs = d.entries.map { EntryHolder(UUID.randomUUID().toString(), it) }
            holders = hs
            expandedKey = hs.firstOrNull()?.key
        }
    }

    val currentBook = book
    val metaDraft = baseDraft
    ScaffoldPage(
        title = stringResource(R.string.worldbook_edit_title),
        onBack = onBack,
        modifier = Modifier.imePadding(),
    ) {
        if (currentBook == null || metaDraft == null) {
            return@ScaffoldPage
        }

        item(key = "book_info") {
            Card(
                modifier = Modifier
                    .padding(horizontal = CharacterCardPadding)
                    .padding(bottom = 12.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CharacterTextField(
                        label = stringResource(R.string.worldbook_book_name_label),
                        value = bookName,
                        onChange = { value -> bookName = value },
                        enabled = true,
                        singleLine = true,
                    )
                    SwitchPreference(
                        title = stringResource(R.string.worldbook_enabled_title),
                        summary = stringResource(R.string.worldbook_enabled_summary),
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        item(key = "entries_header") {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                CharacterFieldGroupLabel(stringResource(R.string.character_worldbook_entries_section))
            }
        }

        holders.forEachIndexed { index, holder ->
            item(key = "entry_${holder.key}") {
                val entry = holder.entry
                val isExpanded = expandedKey == holder.key
                val entryJson = (currentBook.book["entries"] as? kotlinx.serialization.json.JsonArray)
                    ?.getOrNull(index) as? kotlinx.serialization.json.JsonObject
                val unsupported = if (entryJson != null) CharacterWorldbookSupport.reasons(entryJson) else emptyList()
                val entryTitle = entry.name.ifBlank {
                    stringResource(R.string.character_worldbook_entry_default_title, index + 1)
                }
                val entrySummary = when {
                    !entry.enabled -> stringResource(R.string.character_worldbook_entry_disabled)
                    unsupported.isNotEmpty() -> stringResource(
                        R.string.character_worldbook_entry_skipped,
                        unsupported.joinToString(semicolonSep),
                    )
                    entry.constant -> stringResource(R.string.character_worldbook_entry_always_in_context)
                    else -> entry.keys.take(4).joinToString(commaSep).ifBlank {
                        stringResource(R.string.character_worldbook_entry_no_keys)
                    }
                }
                Card(
                    modifier = Modifier
                        .padding(horizontal = CharacterCardPadding)
                        .padding(bottom = 12.dp),
                ) {
                    BasicComponent(
                        title = entryTitle,
                        summary = entrySummary,
                        onClick = { expandedKey = if (isExpanded) null else holder.key },
                        endActions = {
                            Switch(
                                checked = entry.enabled,
                                onCheckedChange = { value ->
                                    holders = holders.map { h ->
                                        if (h.key == holder.key) h.copy(entry = h.entry.copy(enabled = value)) else h
                                    }
                                },
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                            Spacer(Modifier.width(8.dp))
                            ExpandableChevron(
                                expanded = isExpanded,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        },
                    )
                    if (isExpanded) {
                        CharacterWorldbookEntryEditor(
                            entry = entry,
                            enabled = true,
                            unsupported = unsupported,
                            onChange = { transform ->
                                holders = holders.map { h ->
                                    if (h.key == holder.key) h.copy(entry = transform(h.entry)) else h
                                }
                            },
                            onDelete = {
                                holders = holders.filterNot { it.key == holder.key }
                                if (expandedKey == holder.key) expandedKey = null
                            },
                        )
                    }
                }
            }
        }

        item(key = "add_entry") {
            TextButton(
                text = stringResource(R.string.character_worldbook_add_entry),
                onClick = {
                    val h = EntryHolder(
                        key = UUID.randomUUID().toString(),
                        entry = CharacterBookEntryDraft(insertionOrder = holders.size),
                    )
                    holders = holders + h
                    expandedKey = h.key
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CharacterCardPadding)
                    .padding(bottom = 12.dp),
            )
        }

        item(key = "save_delete") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = CharacterCardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    text = stringResource(R.string.worldbook_save),
                    onClick = {
                        val cleanName = bookName.trim().ifBlank {
                            context.getString(R.string.worldbook_default_name)
                        }
                        val cleanedEntries = holders.mapIndexed { i, h ->
                            val e = h.entry
                            e.copy(
                                keys = e.keys.map(String::trim).filter(String::isNotEmpty),
                                secondaryKeys = e.secondaryKeys.map(String::trim).filter(String::isNotEmpty),
                                insertionOrder = if (e.insertionOrder >= 0) e.insertionOrder else i,
                            )
                        }
                        val draftForWrite = metaDraft.copy(name = cleanName, entries = cleanedEntries)
                        val newBook = buildBookJson(currentBook.book, draftForWrite, cleanName)
                        scope.launch {
                            GlobalWorldbookRepository.save(
                                context,
                                currentBook.copy(
                                    name = cleanName,
                                    enabled = enabled,
                                    updatedAt = System.currentTimeMillis(),
                                    book = newBook,
                                ),
                            )
                            onBack()
                        }
                    },
                    enabled = true,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
                TextButton(
                    text = stringResource(
                        if (confirmDelete) R.string.worldbook_delete_confirm else R.string.worldbook_delete,
                    ),
                    onClick = {
                        if (!confirmDelete) {
                            confirmDelete = true
                        } else {
                            scope.launch {
                                GlobalWorldbookRepository.delete(context, currentBook.id)
                                onBack()
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                )
            }
        }
    }
}
