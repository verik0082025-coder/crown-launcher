
package ru.crown.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

object Updater {

    private const val HASH_URL =
        "https://raw.githubusercontent.com/verik0082025-coder/crown-launcher/main/hash.json"

    private data class Archive(
        val url: String,
        val size: Long,
        val name: String
    )

    private data class CacheFile(
        val path: String,
        val size: Long
    )

    private val archives = listOf(
        Archive(
            "https://github.com/verik0082025-coder/crown-launcher/releases/download/v1.0/cache_part1.zip.zip",
            1498970993L,
            "cache_part1.zip"
        ),
        Archive(
            "https://github.com/verik0082025-coder/crown-launcher/releases/download/v1.0/cache_part2.zip.zip",
            1258084789L,
            "cache_part2.zip"
        ),
        Archive(
            "https://github.com/verik0082025-coder/crown-launcher/releases/download/v1.0/cache_part3.zip.zip",
            283608976L,
            "cache_part3.zip"
        )
    )

    fun gameDir(ctx: Context): File {
        val base = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        return File(base, "crown").apply {
            if (!exists()) mkdirs()
        }
    }

    suspend fun update(
        ctx: Context,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ) = withContext(Dispatchers.IO) {

        val dir = gameDir(ctx)

        onProgress(0.02f, "Проверка списка игровых файлов...")

        val manifestText = downloadManifest()
        val json = JSONArray(manifestText)

        val expected = LinkedHashMap<String, CacheFile>()

        for (i in 0 until json.length()) {
            val item = json.getJSONObject(i)

            val path = (
                item.getString("path") + item.getString("name")
            ).replace('\\', '/').trimStart('/')

            if (path.isBlank() ||
                path.split('/').any { it == ".." }
            ) {
                throw IOException("Некорректный путь: $path")
            }

            val size = item.getLong("size")

            if (size < 0) {
                throw IOException("Некорректный размер: $path")
            }

            expected[path] = CacheFile(path, size)
        }

        if (expected.isEmpty()) {
            throw IOException("Список игровых файлов пустой")
        }

        // БЫСТРАЯ ПРОВЕРКА:
        // Если все файлы уже существуют и размеры совпадают,
        // архивы повторно скачивать и распаковывать не нужно.

        onProgress(0.05f, "Проверка установленного кэша...")

        val missingBeforeDownload = findMissingFiles(dir, expected)

        if (missingBeforeDownload.isEmpty()) {
            onProgress(1f, "Кэш уже установлен. Игра готова!")
            return@withContext
        }

        val downloadDir = File(dir, ".downloads").apply {
            mkdirs()
        }

        val totalArchiveSize = archives.sumOf { it.size }
        var downloaded = 0L

        for ((index, archive) in archives.withIndex()) {

            val zipFile = File(downloadDir, archive.name)

            onProgress(
                downloaded.toFloat() / totalArchiveSize * 0.75f,
                "Проверка архива ${index + 1} из ${archives.size}..."
            )

            if (zipFile.exists() &&
                zipFile.length() != archive.size
            ) {
                zipFile.delete()
            }

            if (!zipFile.exists()) {

                onProgress(
                    downloaded.toFloat() / totalArchiveSize * 0.75f,
                    "Скачивание архива ${index + 1} из ${archives.size}..."
                )

                downloadArchive(archive, zipFile) { current ->

                    val progress =
                        (downloaded + current).toFloat() /
                            totalArchiveSize * 0.75f

                    onProgress(
                        progress,
                        "Скачивание архива ${index + 1} из ${archives.size}..."
                    )
                }
            }

            downloaded += archive.size

            onProgress(
                0.75f + (index.toFloat() / archives.size) * 0.20f,
                "Распаковка архива ${index + 1} из ${archives.size}..."
            )

            extractArchive(zipFile, dir, expected)
        }

        onProgress(0.96f, "Финальная проверка кэша...")

        val missingAfterExtraction = findMissingFiles(dir, expected)

        if (missingAfterExtraction.isNotEmpty()) {
            throw IOException(
                "Не удалось проверить ${missingAfterExtraction.size} файлов. " +
                    "Первый файл: ${missingAfterExtraction.first()}"
            )
        }

        downloadDir.deleteRecursively()

        onProgress(1f, "Игра готова к запуску!")
    }

    private fun downloadManifest(): String {

        val connection =
            URL(HASH_URL).openConnection() as HttpURLConnection

        connection.connectTimeout = 30000
        connection.readTimeout = 60000
        connection.instanceFollowRedirects = true

        try {
            val code = connection.responseCode

            if (code !in 200..299) {
                throw IOException("Ошибка списка файлов: HTTP $code")
            }

            return connection.inputStream.bufferedReader().use {
                it.readText()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun findMissingFiles(
        dir: File,
        expected: Map<String, CacheFile>
    ): List<String> {

        val missing = mutableListOf<String>()

        for (file in expected.values) {
            val target = File(dir, file.path)

            if (!target.exists() ||
                !target.isFile ||
                target.length() != file.size
            ) {
                missing.add(file.path)
            }
        }

        return missing
    }

    private fun downloadArchive(
        archive: Archive,
        destination: File,
        onProgress: (Long) -> Unit
    ) {

        val temp = File(
            destination.parentFile,
            destination.name + ".part"
        )

        temp.delete()

        val connection =
            URL(archive.url).openConnection() as HttpURLConnection

        connection.connectTimeout = 30000
        connection.readTimeout = 120000
        connection.instanceFollowRedirects = true

        try {
            val code = connection.responseCode

            if (code !in 200..299) {
                throw IOException(
                    "Ошибка загрузки ${archive.name}: HTTP $code"
                )
            }

            var received = 0L

            connection.inputStream.use { input ->
                FileOutputStream(temp).use { output ->

                    val buffer = ByteArray(64 * 1024)

                    while (true) {
                        val count = input.read(buffer)

                        if (count < 0) break

                        output.write(buffer, 0, count)
                        received += count

                        onProgress(received)
                    }

                    output.fd.sync()
                }
            }

            if (received != archive.size) {
                throw IOException(
                    "Неверный размер ${archive.name}: " +
                        "$received из ${archive.size}"
                )
            }

            destination.delete()

            if (!temp.renameTo(destination)) {
                throw IOException(
                    "Не удалось сохранить ${archive.name}"
                )
            }

        } catch (e: Exception) {
            temp.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private fun extractArchive(
        zipFile: File,
        destination: File,
        expected: Map<String, CacheFile>
    ) {

        ZipInputStream(
            BufferedInputStream(FileInputStream(zipFile))
        ).use { zip ->

            while (true) {

                val entry = zip.nextEntry ?: break

                if (!entry.isDirectory) {

                    val entryPath = entry.name
                        .replace('\\', '/')
                        .removePrefix("./")
                        .trimStart('/')

                    if (entryPath.split('/').any { it == ".." }) {
                        throw IOException(
                            "Недопустимый путь в архиве: $entryPath"
                        )
                    }

                    val possiblePaths = listOf(
                        entryPath,
                        "files/$entryPath"
                    )

                    val cacheFile = possiblePaths
                        .firstNotNullOfOrNull { expected[it] }

                    if (cacheFile != null) {

                        val target = File(destination, cacheFile.path)

                        if (target.exists() &&
                            target.isFile &&
                            target.length() == cacheFile.size
                        ) {
                            zip.closeEntry()
                            continue
                        }

                        val canonicalRoot =
                            destination.canonicalPath + File.separator

                        val canonicalTarget = target.canonicalPath

                        if (!canonicalTarget.startsWith(canonicalRoot)) {
                            throw IOException(
                                "Недопустимый путь: ${cacheFile.path}"
                            )
                        }

                        target.parentFile?.mkdirs()

                        val temp = File(
                            target.parentFile,
                            target.name + ".part"
                        )

                        temp.delete()

                        try {
                            FileOutputStream(temp).use { output ->

                                val buffer = ByteArray(64 * 1024)
                                var written = 0L

                                while (true) {
                                    val count = zip.read(buffer)

                                    if (count < 0) break

                                    written += count

                                    if (written > cacheFile.size) {
                                        throw IOException(
                                            "Неверный размер: ${cacheFile.path}"
                                        )
                                    }

                                    output.write(buffer, 0, count)
                                }

                                output.fd.sync()

                                if (written != cacheFile.size) {
                                    throw IOException(
                                        "Неполный файл: ${cacheFile.path}"
                                    )
                                }
                            }

                            target.delete()

                            if (!temp.renameTo(target)) {
                                throw IOException(
                                    "Не удалось сохранить ${cacheFile.path}"
                                )
                            }

                        } catch (e: Exception) {
                            temp.delete()
                            throw e
                        }
                    }
                }

                zip.closeEntry()
            }
        }
    }
}
