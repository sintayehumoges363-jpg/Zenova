package com.example.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipImportSummary(
    val entriesImported: Int,
    val photosRestored: Int
)

/**
 * Self-contained offline ZIP backup packager combining zenova_backup.json and compressed photos.
 * Uses strict filename sanitization and byte limits to prevent zip-slip or decompression bombs.
 */
object ZipBackupManager {

    private const val MANIFEST_NAME = "zenova_backup.json"
    private const val MEDIA_FOLDER_PREFIX = "media/"
    private const val MEDIA_DIR_NAME = "zenova_media"
    private const val MAX_JSON_BYTES = 10L * 1024L * 1024L // 10 MB
    private const val MAX_MEDIA_FILE_BYTES = 8L * 1024L * 1024L // 8 MB per compressed photo

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(ZenovaBackupPayload::class.java).indent("  ")

    suspend fun writeZipBackup(
        outputStream: OutputStream,
        entries: List<JournalEntryEntity>,
        profileName: String,
        profileEmail: String
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val userEntries = entries.filterNot { it.isSample }
        val mediaFilesToPack = linkedMapOf<String, File>()

        val dtos = userEntries.map { entry ->
            val safeFileName = entry.localImagePath
                ?.takeIf { it.isNotBlank() }
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.isFile }
                ?.let { file ->
                    val cleanName = sanitizeFileName(file.name)
                    if (cleanName != null) {
                        mediaFilesToPack[cleanName] = file
                        cleanName
                    } else null
                }

            BackupEntryDto(
                id = entry.id,
                title = entry.title,
                body = entry.body,
                categoryKey = entry.categoryKey,
                moodKey = entry.moodKey,
                status = entry.status,
                isBookmarked = entry.isBookmarked,
                isSample = false,
                sampleImageKey = entry.sampleImageKey,
                mediaFileName = safeFileName,
                originalBytes = entry.originalBytes,
                compressedBytes = entry.compressedBytes,
                authorName = entry.authorName,
                createdAt = entry.createdAt,
                updatedAt = entry.updatedAt
            )
        }

        val payload = ZenovaBackupPayload(
            exportedAt = System.currentTimeMillis(),
            profileName = profileName,
            profileEmail = profileEmail,
            entries = dtos
        )
        val jsonBytes = backupAdapter.toJson(payload).toByteArray(Charsets.UTF_8)

        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_NAME))
            zip.write(jsonBytes)
            zip.closeEntry()

            mediaFilesToPack.forEach { (safeName, file) ->
                zip.putNextEntry(ZipEntry("$MEDIA_FOLDER_PREFIX$safeName"))
                file.inputStream().use { input ->
                    input.copyTo(zip)
                }
                zip.closeEntry()
            }
            zip.finish()
        }

        dtos.size to mediaFilesToPack.size
    }

    suspend fun readZipOrJsonBackup(
        context: Context,
        inputStream: InputStream
    ): Result<Pair<List<JournalEntryEntity>, ZipImportSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = readBounded(inputStream, MAX_JSON_BYTES * 8)
            val isZip = rawBytes.size >= 4 &&
                rawBytes[0] == 0x50.toByte() &&
                rawBytes[1] == 0x4B.toByte()

            if (!isZip) {
                val jsonText = rawBytes.toString(Charsets.UTF_8)
                val entries = parsePayloadToEntities(jsonText, emptyMap())
                return@runCatching entries to ZipImportSummary(entries.size, 0)
            }

            val mediaDir = File(context.filesDir, MEDIA_DIR_NAME).apply { mkdirs() }
            val canonicalMediaRoot = mediaDir.canonicalPath + File.separator
            var manifestJson: String? = null
            val restoredFiles = mutableMapOf<String, Pair<String, Long>>()

            ZipInputStream(rawBytes.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    if (!entry.isDirectory) {
                        when {
                            name == MANIFEST_NAME -> {
                                val data = readBounded(zis, MAX_JSON_BYTES)
                                manifestJson = data.toString(Charsets.UTF_8)
                            }
                            name.startsWith(MEDIA_FOLDER_PREFIX) -> {
                                val leaf = sanitizeFileName(name.removePrefix(MEDIA_FOLDER_PREFIX))
                                if (leaf != null) {
                                    val target = File(mediaDir, leaf)
                                    // Strict zip-slip guard
                                    if (target.canonicalPath.startsWith(canonicalMediaRoot)) {
                                        val bytes = readBounded(zis, MAX_MEDIA_FILE_BYTES)
                                        FileOutputStream(target).use { out ->
                                            out.write(bytes)
                                            out.flush()
                                        }
                                        restoredFiles[leaf] = target.absolutePath to target.length()
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val json = manifestJson
                ?: throw IllegalArgumentException("ZIP archive is missing $MANIFEST_NAME.")
            val entities = parsePayloadToEntities(json, restoredFiles)
            entities to ZipImportSummary(
                entriesImported = entities.size,
                photosRestored = restoredFiles.size
            )
        }
    }

    private fun parsePayloadToEntities(
        json: String,
        restoredFiles: Map<String, Pair<String, Long>>
    ): List<JournalEntryEntity> {
        val payload = backupAdapter.fromJson(json)
            ?: throw IllegalArgumentException("Backup file could not be parsed.")

        return payload.entries.mapNotNull { dto ->
            if (dto.title.isBlank() && dto.body.isBlank()) return@mapNotNull null
            val restored = dto.mediaFileName?.let { restoredFiles[it] }
            JournalEntryEntity(
                id = dto.id.ifBlank { UUID.randomUUID().toString() },
                title = dto.title.trim(),
                body = dto.body.trim(),
                categoryKey = EntryCategory.fromKey(dto.categoryKey).key,
                moodKey = EntryMood.fromKey(dto.moodKey).key,
                status = if (dto.status == EntryStatus.DRAFT.name) {
                    EntryStatus.DRAFT.name
                } else {
                    EntryStatus.PUBLISHED.name
                },
                isBookmarked = dto.isBookmarked,
                isSample = false,
                localImagePath = restored?.first,
                sampleImageKey = dto.sampleImageKey,
                originalBytes = if (restored != null) dto.originalBytes.coerceAtLeast(restored.second) else 0L,
                compressedBytes = restored?.second ?: 0L,
                authorName = dto.authorName.ifBlank { "Local Writer" },
                createdAt = if (dto.createdAt > 0L) dto.createdAt else System.currentTimeMillis(),
                updatedAt = if (dto.updatedAt > 0L) dto.updatedAt else System.currentTimeMillis()
            )
        }
    }

    private fun sanitizeFileName(raw: String): String? {
        if (raw.contains("/") || raw.contains("\\") || raw.contains("..")) return null
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned.length > 80) return null
        val allowed = Regex("^[A-Za-z0-9._-]+\\.(jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE)
        return if (allowed.matches(cleaned)) cleaned else null
    }

    private fun readBounded(stream: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("Backup entry exceeds maximum allowed size.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}
