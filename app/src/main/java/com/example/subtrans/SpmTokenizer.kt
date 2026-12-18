// language: Kotlin, file: SpmTokenizer.kt, target: Android, NLLB tokenizer via JNI
package com.example.subtrans

import org.json.JSONObject
import java.io.File

// فقط کلاس توکنایزر؛ تعریف SpmNative در فایل SpmNative.kt است
class SpmTokenizer(
    modelFile: File,
    langIdsFile: File
) : Tokenizer {

    // lang_ids.json از اسکریپت export ساخته می‌شود: {"pes_Arab": 256xxx, ...}
    private val langIds: Map<String, Int> =
        JSONObject(langIdsFile.readText(Charsets.UTF_8)).let { json ->
            json.keys().asSequence().associateWith { json.getInt(it) }
        }

    private val handle: Long = SpmNative.nativeLoad(modelFile.absolutePath)
    private var closed = false

    override fun encode(text: String): IntArray {
        check(!closed) { "توکنایزر بسته شده است." }
        return SpmNative.nativeEncode(handle, text)
    }

    override fun decode(ids: IntArray): String {
        check(!closed) { "توکنایزر بسته شده است." }
        return SpmNative.nativeDecode(handle, ids)
    }

    override fun tokenId(token: String): Int =
        langIds[token] ?: error("کد زبان ناشناخته: $token")

    override fun close() {
        if (!closed) {
            closed = true
            SpmNative.nativeRelease(handle)
        }
    }
}
