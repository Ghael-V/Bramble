// SPDX-FileCopyrightText: 2026 Bramble Project
// SPDX-License-Identifier: LicenseRef-PolyForm-Shield-1.0.0

package dev.bramble.frontend.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Walks the SAF folders of a platform and returns its games. Uses DocumentsContract directly:
 * DocumentFile does one query per property and is far too slow for big libraries.
 */
class Scanner(private val resolver: ContentResolver) {

    private data class Entry(val docId: String, val name: String, val isDir: Boolean, val size: Long)

    fun scan(platform: Platform, onProgress: (String) -> Unit = {}): List<Game> {
        val games = mutableListOf<Game>()
        val exts = platform.extensions.map { it.lowercase() }.toSet()
        val markers = platform.markerFiles.map { it.lowercase() }.toSet()
        for (folder in platform.folders) {
            val tree = Uri.parse(folder)
            val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: continue
            walk(tree, rootId, displayName(rootId), 0, platform, exts, markers, games, onProgress)
        }
        return games.distinctBy { it.id }
    }

    private fun walk(
        tree: Uri,
        docId: String,
        dirName: String,
        depth: Int,
        platform: Platform,
        exts: Set<String>,
        markers: Set<String>,
        out: MutableList<Game>,
        onProgress: (String) -> Unit,
    ) {
        if (depth > MAX_DEPTH) return
        onProgress(dirName)
        val children = list(tree, docId)

        // A marker file makes the whole folder one game.
        val marker = children.firstOrNull { !it.isDir && it.name.lowercase() in markers }
        if (marker != null) {
            out += folderGame(tree, docId, dirName, marker, children, platform)
            return
        }

        for (child in children) {
            if (child.isDir) {
                if (child.name.startsWith(".") || child.name.endsWith(".data", ignoreCase = true)) continue
                walk(tree, child.docId, child.name, depth + 1, platform, exts, markers, out, onProgress)
            } else if (child.name.substringAfterLast('.', "").lowercase() in exts) {
                out += fileGame(tree, child, platform)
            }
        }
    }

    private fun fileGame(tree: Uri, file: Entry, platform: Platform): Game {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, file.docId).toString()
        val stem = file.name.substringBeforeLast('.')
        return Game(
            id = uri,
            platformId = platform.id,
            title = cleanTitle(stem),
            uri = uri,
            path = pathFromDocId(file.docId),
            fileName = file.name,
            sizeBytes = file.size,
            titleId = SWITCH_TITLE_ID.find(stem)?.value?.uppercase(),
        )
    }

    private fun folderGame(
        tree: Uri,
        dirId: String,
        dirName: String,
        marker: Entry,
        children: List<Entry>,
        platform: Platform,
    ): Game {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, marker.docId).toString()
        var title = cleanTitle(dirName)
        var titleId: String? = null
        var tag: String? = null
        var icon: String? = null

        // PlayStation layout: sce_sys/param.json (PS5) or sce_sys/param.sfo (PS4), and icon0.png.
        children.firstOrNull { it.isDir && it.name.equals("sce_sys", ignoreCase = true) }?.let { sys ->
            val files = list(tree, sys.docId)
            files.firstOrNull { it.name.equals("icon0.png", ignoreCase = true) }?.let {
                icon = DocumentsContract.buildDocumentUriUsingTree(tree, it.docId).toString()
            }
            val json = files.firstOrNull { it.name.equals("param.json", ignoreCase = true) }
            val sfo = files.firstOrNull { it.name.equals("param.sfo", ignoreCase = true) }
            when {
                json != null -> readBytes(tree, json.docId, 1 shl 20)?.let { parseParamJson(it) }?.let {
                    it.first?.let { t -> title = t }
                    titleId = it.second
                }
                sfo != null -> readBytes(tree, sfo.docId, 1 shl 16)?.let { parseSfo(it) }?.let {
                    it["TITLE"]?.let { t -> title = t }
                    titleId = it["TITLE_ID"]
                    tag = "PS4"
                }
            }
        }
        val size = children.filter { !it.isDir }.sumOf { it.size }
        return Game(
            id = uri,
            platformId = platform.id,
            title = title,
            uri = uri,
            path = pathFromDocId(marker.docId),
            fileName = dirName,
            sizeBytes = size,
            iconUri = icon,
            titleId = titleId,
            tag = tag,
        )
    }

    private fun list(tree: Uri, docId: String): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE)
        val out = mutableListOf<Entry>()
        runCatching {
            resolver.query(uri, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    out += Entry(id, name, c.getString(2) == Document.MIME_TYPE_DIR, if (c.isNull(3)) 0 else c.getLong(3))
                }
            }
        }
        return out
    }

    private fun readBytes(tree: Uri, docId: String, max: Int): ByteArray? = runCatching {
        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, docId))?.use { s ->
            // InputStream.readNBytes needs API 33.
            val buf = ByteArray(max)
            var total = 0
            while (total < max) {
                val n = s.read(buf, total, max - total)
                if (n < 0) break
                total += n
            }
            buf.copyOf(total)
        }
    }.getOrNull()

    companion object {
        private const val MAX_DEPTH = 6
        private val SWITCH_TITLE_ID = Regex("(?i)\\b01[0-9a-f]{14}\\b")

        /** "Super Game (USA) [0100ABC...][v0].nsp" -> "Super Game". */
        fun cleanTitle(raw: String): String {
            val cleaned = raw
                .replace(Regex("\\[[^]]*]"), " ")
                .replace(Regex("\\([^)]*\\)"), " ")
                .replace('_', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifEmpty { raw }
        }

        private fun displayName(docId: String) = docId.substringAfterLast(':').substringAfterLast('/').ifEmpty { docId }

        /**
         * Maps an ExternalStorageProvider document id to a real path, for emulators that take
         * paths (they hold all-files access themselves). Other providers have no path.
         */
        fun pathFromDocId(docId: String): String? {
            val volume = docId.substringBefore(':', "")
            val rel = docId.substringAfter(':', "")
            return when {
                volume == "raw" -> rel
                volume == "primary" -> "/storage/emulated/0/$rel".trimEnd('/')
                volume.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")) -> "/storage/$volume/$rel".trimEnd('/')
                else -> null
            }
        }

        /** PS5 param.json: (title in the device language or the default one, title id). */
        fun parseParamJson(bytes: ByteArray): Pair<String?, String?>? = runCatching {
            val root = JSONObject(String(bytes, Charsets.UTF_8))
            val loc = root.optJSONObject("localizedParameters")
            val wanted = listOfNotNull(
                Locale.getDefault().toLanguageTag(),
                loc?.optString("defaultLanguage"),
                "en-US",
            )
            val title = wanted.firstNotNullOfOrNull { lang ->
                loc?.optJSONObject(lang)?.optString("titleName")?.takeIf { it.isNotBlank() }
            }
            title to root.optString("titleId").takeIf { it.isNotBlank() }
        }.getOrNull()

        /** PS4 param.sfo: the UTF-8 string entries. */
        fun parseSfo(bytes: ByteArray): Map<String, String>? = runCatching {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (b.getInt(0) != 0x46535000) return null // "\0PSF"
            val keyTable = b.getInt(8)
            val dataTable = b.getInt(12)
            val count = b.getInt(16)
            val out = mutableMapOf<String, String>()
            for (i in 0 until count) {
                val e = 20 + i * 16
                val keyOff = b.getShort(e).toInt() and 0xFFFF
                val fmt = b.getShort(e + 2).toInt() and 0xFFFF
                val len = b.getInt(e + 4)
                val dataOff = b.getInt(e + 12)
                val keyStart = keyTable + keyOff
                var keyEnd = keyStart
                while (keyEnd < bytes.size && bytes[keyEnd] != 0.toByte()) keyEnd++
                val key = String(bytes, keyStart, keyEnd - keyStart, Charsets.UTF_8)
                if (fmt == 0x0204 || fmt == 0x0004) {
                    val start = dataTable + dataOff
                    val value = String(bytes, start, len.coerceAtMost(bytes.size - start), Charsets.UTF_8).trimEnd('\u0000')
                    out[key] = value
                }
            }
            out
        }.getOrNull()
    }
}
