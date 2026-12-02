package com.example.model

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class SavedProjectMeta(
    val id: String,
    val name: String,
    val aspectRatio: AspectRatioPreset,
    val fps: Int,
    val durationFrames: Int,
    val layerCount: Int,
    val lastModifiedMs: Long
)

/**
 * Local file-based project store under `context.filesDir/projects/` using `.framecut` JSON files
 * (with seamless backward-compatible reading of legacy `.kinegraph` project files), atomic temp-file
 * writes to prevent corruption on process death, strict path confinement, and Android SAF
 * `.framecut` / `.kinegraph` backup import/export.
 */
object ProjectRepository {

    private const val PROJECTS_DIR_NAME = "projects"
    const val FILE_EXT = ".framecut"
    const val LEGACY_FILE_EXT = ".kinegraph"
    private const val PREFS_NAME = "framecut_workspace_prefs"
    private const val LEGACY_PREFS_NAME = "kinegraph_workspace_prefs"
    private const val KEY_LAST_ACTIVE_PROJECT_ID = "last_active_project_id"
    private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}$")

    fun generateNewProjectId(): String =
        "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    fun sanitizeProjectId(rawId: String): String {
        val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)
        return cleaned.ifBlank { generateNewProjectId() }
    }

    fun isSupportedProjectFileName(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(FILE_EXT) || lower.endsWith(LEGACY_FILE_EXT)
    }

    fun stripProjectExtension(fileName: String): String = when {
        fileName.endsWith(FILE_EXT, ignoreCase = true) -> fileName.dropLast(FILE_EXT.length)
        fileName.endsWith(LEGACY_FILE_EXT, ignoreCase = true) -> fileName.dropLast(LEGACY_FILE_EXT.length)
        else -> fileName
    }

    fun getProjectsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, PROJECTS_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Resolves a `.framecut` project file strictly confined inside [projectsDir] (blocks path traversal).
     */
    fun resolveConfinedProjectFile(projectsDir: File, projectId: String, extension: String = FILE_EXT): File {
        require(SAFE_ID_REGEX.matches(projectId)) { "Invalid project ID format." }
        require(extension == FILE_EXT || extension == LEGACY_FILE_EXT) { "Unsupported project extension." }
        val baseCanonical = projectsDir.canonicalFile
        val target = File(baseCanonical, "$projectId$extension").canonicalFile
        val basePrefix = baseCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        require(target.path.startsWith(basePrefix)) { "Project path escaped projects directory." }
        return target
    }

    fun getLastActiveProjectId(context: Context): String? {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getString(KEY_LAST_ACTIVE_PROJECT_ID, null)?.takeIf { SAFE_ID_REGEX.matches(it) }
        if (current != null) return current
        val legacyPrefs = appCtx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        return legacyPrefs.getString(KEY_LAST_ACTIVE_PROJECT_ID, null)?.takeIf { SAFE_ID_REGEX.matches(it) }
    }

    fun setLastActiveProjectId(context: Context, projectId: String) {
        if (!SAFE_ID_REGEX.matches(projectId)) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LAST_ACTIVE_PROJECT_ID, projectId).apply()
    }

    suspend fun listProjects(context: Context): List<SavedProjectMeta> = withContext(Dispatchers.IO) {
        val dir = getProjectsDir(context)
        val files = dir.listFiles { file ->
            file.isFile && isSupportedProjectFileName(file.name)
        } ?: return@withContext emptyList()

        // Prefer .framecut over legacy .kinegraph if both exist for the same projectId
        val dedupedById = linkedMapOf<String, File>()
        files.sortedBy { if (it.name.endsWith(FILE_EXT, ignoreCase = true)) 0 else 1 }.forEach { file ->
            val id = stripProjectExtension(file.name)
            if (SAFE_ID_REGEX.matches(id) && id !in dedupedById) {
                dedupedById[id] = file
            }
        }

        dedupedById.entries.mapNotNull { (id, file) ->
            runCatching {
                val raw = file.readText(Charsets.UTF_8)
                val parsed = ProjectSerializer.fromJson(raw).getOrThrow()
                SavedProjectMeta(
                    id = id,
                    name = parsed.name.ifBlank { "FrameCut Project" },
                    aspectRatio = parsed.composition.aspectRatio,
                    fps = parsed.composition.fps,
                    durationFrames = parsed.composition.durationFrames,
                    layerCount = parsed.layers.size,
                    lastModifiedMs = file.lastModified()
                )
            }.getOrNull()
        }.sortedByDescending { it.lastModifiedMs }
    }

    suspend fun saveProject(
        context: Context,
        projectId: String,
        project: StudioProject
    ): Result<SavedProjectMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val safeId = sanitizeProjectId(projectId)
            val dir = getProjectsDir(context)
            val target = resolveConfinedProjectFile(dir, safeId, FILE_EXT)
            val tempFile = File(dir, "$safeId$FILE_EXT.tmp")

            val json = ProjectSerializer.toJson(project, indentSpaces = 2)
            tempFile.writeText(json, Charsets.UTF_8)
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }

            // Clean up legacy .kinegraph copy once migrated cleanly to .framecut
            val legacyFile = resolveConfinedProjectFile(dir, safeId, LEGACY_FILE_EXT)
            if (legacyFile.exists()) {
                runCatching { legacyFile.delete() }
            }

            SavedProjectMeta(
                id = safeId,
                name = project.name.ifBlank { "FrameCut Project" },
                aspectRatio = project.composition.aspectRatio,
                fps = project.composition.fps,
                durationFrames = project.composition.durationFrames,
                layerCount = project.layers.size,
                lastModifiedMs = target.lastModified()
            )
        }
    }

    suspend fun loadProject(context: Context, projectId: String): Result<StudioProject> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = getProjectsDir(context)
                val primaryFile = resolveConfinedProjectFile(dir, projectId, FILE_EXT)
                val legacyFile = resolveConfinedProjectFile(dir, projectId, LEGACY_FILE_EXT)
                val file = when {
                    primaryFile.exists() -> primaryFile
                    legacyFile.exists() -> legacyFile
                    else -> error("Project file not found.")
                }
                val raw = file.readText(Charsets.UTF_8)
                ProjectSerializer.fromJson(raw).getOrThrow()
            }
        }

    suspend fun deleteProject(context: Context, projectId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = getProjectsDir(context)
                val primaryFile = resolveConfinedProjectFile(dir, projectId, FILE_EXT)
                val legacyFile = resolveConfinedProjectFile(dir, projectId, LEGACY_FILE_EXT)
                if (primaryFile.exists()) {
                    check(primaryFile.delete()) { "Could not delete project file." }
                }
                if (legacyFile.exists()) {
                    runCatching { legacyFile.delete() }
                }
            }
        }

    suspend fun exportProjectToUri(
        context: Context,
        project: StudioProject,
        targetUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = ProjectSerializer.toJson(project, indentSpaces = 2)
            context.applicationContext.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file stream.")
        }
    }

    suspend fun importProjectFromUri(
        context: Context,
        sourceUri: Uri
    ): Result<StudioProject> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.applicationContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read selected project file.")
            ProjectSerializer.fromJson(raw).getOrThrow()
        }
    }

    fun createBlankProject(
        name: String,
        aspectRatio: AspectRatioPreset,
        fps: Int,
        durationFrames: Int
    ): StudioProject {
        val cleanName = name.trim().ifBlank { "FrameCut Project" }.take(48)
        val cleanFps = if (fps == 60) 60 else 30
        val cleanDuration = durationFrames.coerceIn(30, 1800)
        val comp = CompositionSettings(
            aspectRatio = aspectRatio,
            fps = cleanFps,
            durationFrames = cleanDuration,
            backgroundColorHex = "#101217"
        )
        val titleLayer = MotionLayer(
            id = "layer_title_${UUID.randomUUID().toString().take(6)}",
            name = "Main Title",
            type = LayerType.TEXT,
            x = comp.width * 0.5f,
            y = comp.height * 0.5f,
            text = "حركة وإبداع",
            font = StudioFont.CAIRO,
            fontSize = if (aspectRatio == AspectRatioPreset.RATIO_9_16) 64f else 84f,
            textColorHex = "#F3F4F6"
        )
        return StudioProject(
            name = cleanName,
            composition = comp,
            layers = listOf(titleLayer)
        )
    }
}
