// language: Kotlin, file: ModelStore.kt, target: Android
package com.example.subtrans

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// آدرس Release گیت‌هاب را با نام کاربری خودتان جایگزین کنید
private const val MODEL_URL =
    "https://github.com/YOUR_USER/subtrans/releases/download/models-v1/nllb-int8.zip"

object ModelStore {
    // فقط این فایل‌ها داخل zip پذیرفته می‌شوند
    val REQUIRED = listOf(
        "encoder_model.onnx",
        "decoder_model.onnx",
        "sentencepiece.bpe.model",
        "lang_ids.json"
    )

    fun nllbDir(context: Context): File = File(context.filesDir, "nllb").apply { mkdirs() }

    fun isNllbInstalled(context: Context): Boolean =
        REQUIRED.all { File(nllbDir(context), it).exists() }

    // دانلود zip از Release گیت‌هاب و نصب آن
    fun downloadInApp(context: Context, onProgress: (Float) -> Unit) {
        val tmp = File(context.cacheDir, "nllb-download.zip")
        val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connect()
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                error("دانلود ناموفق بود (کد ${conn.responseCode})")
            }
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            var read = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        onProgress(read.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        try {
            tmp.inputStream().use { importFrom(context, it) }
        } finally {
            tmp.delete()
        }
    }

    // ایمپورت zip از هر منبعی (حافظه، درایو، ایمیل)
    fun importFrom(context: Context, input: InputStream) {
        val dir = nllbDir(context)
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                // فقط نام فایل را برمی‌داریم و مسیر داخل zip را نادیده می‌گیریم
                val name = File(entry.name).name
                if (!entry.isDirectory && name in REQUIRED) {
                    FileOutputStream(File(dir, name)).use { zis.copyTo(it) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    // اکسپورت مدل به zip برای ذخیره یا ارسال
    fun exportTo(context: Context, output: OutputStream) {
        val dir = nllbDir(context)
        ZipOutputStream(output).use { zos ->
            REQUIRED.forEach { name ->
                zos.putNextEntry(ZipEntry(name))
                File(dir, name).inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }
}
