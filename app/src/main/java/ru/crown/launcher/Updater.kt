package ru.crown.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Формат манифеста (JSON), который отдаёт ваш сервер:
 * {"version":"1.0","files":[{"name":"cache/data.pak","url":"https://.../data.pak","size":12345}]}
 */
object Updater {
    // TODO: подставьте свой адрес
    const val MANIFEST_URL = "https://example.com/crown/manifest.json"

    fun gameDir(ctx: Context): File =
        File(ctx.getExternalFilesDir(null), "crown").apply { mkdirs() }

    suspend fun update(ctx: Context, onProgress: (Float, String) -> Unit) = withContext(Dispatchers.IO) {
        onProgress(0f, "Проверка обновлений…")
        val json = JSONObject(URL(MANIFEST_URL).readText())
        val files = json.getJSONArray("files")
        val dir = gameDir(ctx)

        val todo = (0 until files.length()).map { files.getJSONObject(it) }.filter {
            val f = File(dir, it.getString("name"))
            !f.exists() || f.length() != it.getLong("size")
        }
        val total = todo.sumOf { it.getLong("size") }.coerceAtLeast(1)
        var done = 0L

        for (item in todo) {
            val target = File(dir, item.getString("name")).apply { parentFile?.mkdirs() }
            onProgress(done.toFloat() / total, "Загрузка: ${item.getString("name")}")
            val conn = URL(item.getString("url")).openConnection() as HttpURLConnection
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done.toFloat() / total, "Загрузка: ${item.getString("name")}")
                    }
                }
            }
        }
        onProgress(1f, "Игра готова к запуску")
    }
}
