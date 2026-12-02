package com.example.model

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class ImportedFont(
    val id: String,
    val displayName: String,
    val fileName: String,
    val addedAtMs: Long
)

/**
 * Persists user-imported `.ttf` and `.otf` fonts under `context.filesDir/fonts/` with
 * strict path confinement, OpenType/TrueType magic-byte verification, JSON registry persistence,
 * and a thread-safe [Typeface] cache shared by Live Stage, Inspector, and Offline Exporters.
 */
object CustomFontRepository {

    private const val FONTS_DIR_NAME = "fonts"
    private const val REGISTRY_FILE_NAME = "fonts_registry.json"
    private const val MAX_FONT_BYTES = 25L * 1024L * 1024L // 25 MB safety ceiling

    private val SAFE_FONT_FILE_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}\\.(ttf|otf)$")
    private val SAFE_FONT_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}$")

    private val typefaceCache = mutableMapOf<String, Typeface>()
    private val registryIndexCache = mutableMapOf<String, String>() // fontId -> safeFileName

    fun getFontsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, FONTS_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun isSupportedFontExtension(rawFileName: String): Boolean {
        val lower = rawFileName.trim().lowercase(Locale.US)
        return lower.endsWith(".ttf") || lower.endsWith(".otf")
    }

    /**
     * Detects TrueType (`00 01 00 00` / `true`) or OpenType (`OTTO`) SFNT font signatures.
     */
    fun detectFontExtensionFromHeader(header: ByteArray): String? {
        if (header.size < 4) return null
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        // TrueType 1.0 (00 01 00 00) or Apple 'true' (74 72 75 65)
        if ((b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
            (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65)
        ) {
            return "ttf"
        }
        // OpenType CFF 'OTTO' (4F 54 54 4F)
        if (b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F) {
            return "otf"
        }
        return null
    }

    fun extractFontFamilyDisplayName(rawFileName: String): String {
        val stripped = rawFileName.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("\\.(ttf|otf)$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[_\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.ifBlank { "Custom Font" }.take(36)
    }

    fun resolveConfinedFontFile(fontsDir: File, safeFileName: String): File {
        require(SAFE_FONT_FILE_REGEX.matches(safeFileName)) { "Invalid font file name." }
        val baseCanonical = fontsDir.canonicalFile
        val target = File(baseCanonical, safeFileName).canonicalFile
        val basePrefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        require(target.path.startsWith(basePrefix)) { "Font path escaped fonts directory." }
        return target
    }

    fun listImportedFontsSync(context: Context): List<ImportedFont> {
        val dir = getFontsDir(context)
        val regFile = File(dir, REGISTRY_FILE_NAME)
        if (!regFile.exists()) return emptyList()
        val raw = runCatching { regFile.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()

        val validFonts = mutableListOf<ImportedFont>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "")
            val displayName = obj.optString("displayName", "")
            val fileName = obj.optString("fileName", "")
            val addedAt = obj.optLong("addedAtMs", 0L)
            if (!SAFE_FONT_ID_REGEX.matches(id) || !SAFE_FONT_FILE_REGEX.matches(fileName)) continue
            val file = runCatching { resolveConfinedFontFile(dir, fileName) }.getOrNull() ?: continue
            if (file.isFile && file.length() > 0L) {
                validFonts.add(
                    ImportedFont(
                        id = id,
                        displayName = displayName.ifBlank { extractFontFamilyDisplayName(fileName) },
                        fileName = fileName,
                        addedAtMs = addedAt
                    )
                )
            }
        }
        synchronized(registryIndexCache) {
            registryIndexCache.clear()
            validFonts.forEach { registryIndexCache[it.id] = it.fileName }
        }
        return validFonts.sortedByDescending { it.addedAtMs }
    }

    suspend fun listImportedFonts(context: Context): List<ImportedFont> = withContext(Dispatchers.IO) {
        listImportedFontsSync(context)
    }

    suspend fun importFontFromUri(context: Context, uri: Uri): Result<ImportedFont> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val rawDisplayName = queryDisplayName(appCtx, uri) ?: "CustomFont.ttf"
                val fontsDir = getFontsDir(appCtx)

                val fontId = "cfont_${UUID.randomUUID().toString().replace("-", "").take(10)}"
                val tempFile = File(fontsDir, "$fontId.tmp")

                var detectedExt: String? = null
                try {
                    appCtx.contentResolver.openInputStream(uri)?.use { input ->
                        val header = ByteArray(4)
                        val headerRead = input.read(header)
                        if (headerRead < 4) error("Selected file is empty or unreadable.")

                        detectedExt = detectFontExtensionFromHeader(header)
                        val extFromName = when {
                            rawDisplayName.lowercase(Locale.US).endsWith(".ttf") -> "ttf"
                            rawDisplayName.lowercase(Locale.US).endsWith(".otf") -> "otf"
                            else -> null
                        }
                        val finalExt = detectedExt ?: extFromName
                            ?: error("Unsupported font format. Please choose a valid .ttf or .otf file.")
                        detectedExt = finalExt

                        var totalBytes = headerRead.toLong()
                        FileOutputStream(tempFile).use { out ->
                            out.write(header, 0, headerRead)
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                totalBytes += read
                                if (totalBytes > MAX_FONT_BYTES) {
                                    error("Font file exceeds 25 MB limit.")
                                }
                                out.write(buf, 0, read)
                            }
                            out.flush()
                        }
                    } ?: error("Unable to open selected font file.")

                    val safeFileName = "$fontId.${detectedExt ?: "ttf"}"
                    val destFile = resolveConfinedFontFile(fontsDir, safeFileName)
                    if (!tempFile.renameTo(destFile)) {
                        tempFile.copyTo(destFile, overwrite = true)
                        tempFile.delete()
                    }

                    // Validate via Android's native FreeType/HarfBuzz Typeface loader
                    val loadedTypeface = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
                    if (loadedTypeface == null) {
                        destFile.delete()
                        error("Invalid or corrupted font file.")
                    }

                    val displayName = extractFontFamilyDisplayName(rawDisplayName)
                    val entry = ImportedFont(
                        id = fontId,
                        displayName = displayName,
                        fileName = safeFileName,
                        addedAtMs = System.currentTimeMillis()
                    )

                    val existing = listImportedFontsSync(appCtx)
                    saveRegistryAtomic(fontsDir, listOf(entry) + existing)

                    synchronized(typefaceCache) {
                        typefaceCache[fontId] = loadedTypeface
                    }
                    synchronized(registryIndexCache) {
                        registryIndexCache[fontId] = safeFileName
                    }

                    entry
                } catch (t: Throwable) {
                    runCatching { tempFile.delete() }
                    throw t
                }
            }
        }

    suspend fun deleteImportedFont(context: Context, fontId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val fontsDir = getFontsDir(appCtx)
                val existing = listImportedFontsSync(appCtx)
                val target = existing.firstOrNull { it.id == fontId }
                if (target != null) {
                    runCatching { resolveConfinedFontFile(fontsDir, target.fileName).delete() }
                }
                val remaining = existing.filterNot { it.id == fontId }
                saveRegistryAtomic(fontsDir, remaining)
                synchronized(typefaceCache) { typefaceCache.remove(fontId) }
                synchronized(registryIndexCache) { registryIndexCache.remove(fontId) }
                Unit
            }
        }

    fun loadTypeface(context: Context, fontId: String?): Typeface? {
        if (fontId.isNullOrBlank() || !SAFE_FONT_ID_REGEX.matches(fontId)) return null
        synchronized(typefaceCache) {
            typefaceCache[fontId]?.let { return it }
        }

        val fileName = synchronized(registryIndexCache) {
            registryIndexCache[fontId]
        } ?: run {
            listImportedFontsSync(context).firstOrNull { it.id == fontId }?.fileName
        } ?: return null

        val dir = getFontsDir(context)
        val file = runCatching { resolveConfinedFontFile(dir, fileName) }.getOrNull() ?: return null
        if (!file.isFile) return null

        val tf = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
        synchronized(typefaceCache) {
            typefaceCache[fontId] = tf
        }
        return tf
    }

    private fun saveRegistryAtomic(fontsDir: File, fonts: List<ImportedFont>) {
        val arr = JSONArray()
        fonts.forEach { f ->
            arr.put(JSONObject().apply {
                put("id", f.id)
                put("displayName", f.displayName)
                put("fileName", f.fileName)
                put("addedAtMs", f.addedAtMs)
            })
        }
        val target = File(fontsDir, REGISTRY_FILE_NAME)
        val tmp = File(fontsDir, "$REGISTRY_FILE_NAME.tmp")
        tmp.writeText(arr.toString(2), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
