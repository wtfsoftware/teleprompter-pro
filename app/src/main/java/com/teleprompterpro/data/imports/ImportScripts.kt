package com.teleprompterpro.data.imports

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import com.teleprompterpro.R
import com.teleprompterpro.domain.model.Script
import com.teleprompterpro.domain.repository.ScriptRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Приём сценариев извне: share-интент (text/plain — EXTRA_TEXT или EXTRA_STREAM),
 * открытые файлы SAF (.txt/.md/.docx). Создаёт новый скрипт, возвращает его id.
 */
@Singleton
class ImportScripts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scripts: ScriptRepository,
) {

    /** true, если intent — приём текста/файла, а не обычный запуск. */
    fun isImport(intent: Intent): Boolean =
        intent.action == Intent.ACTION_SEND ||
            (intent.action == Intent.ACTION_VIEW && intent.data != null)

    suspend fun fromIntent(intent: Intent): Long? {
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.data
        if (uri != null) return fromUri(uri)
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            return fromText(text, subject)
        }
        return null
    }

    suspend fun fromUri(uri: Uri): Long = withContext(Dispatchers.IO) {
        val name = displayName(uri)
        val mime = context.contentResolver.getType(uri)
        val body = context.contentResolver.openInputStream(uri)?.use {
            ImportFiles.read(name, mime, it)
        } ?: throw IllegalArgumentException(context.getString(R.string.err_open_file))
        scripts.save(Script(title = deriveTitle(body), body = body.trim()))
    }

    suspend fun fromText(text: String, title: String? = null): Long =
        scripts.save(Script(title = title?.ifBlank { null } ?: deriveTitle(text), body = text.trim()))

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    internal fun deriveTitle(body: String): String {
        val firstLine = body.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
            .take(60)
            .trimEnd('.', '!', '?')
        return firstLine.ifEmpty { context.getString(R.string.new_script) }
    }
}
