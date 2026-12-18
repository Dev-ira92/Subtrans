// language: Kotlin, file: NllbEngine.kt, target: Android, ONNX Runtime + NLLB
package com.example.subtrans

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class NllbEngine(private val appContext: Context) : TranslationEngine {
    override val id = "nllb"
    override val title = "NLLB-600M: بهترین کیفیت فارسی (حدود ۷۰۰ مگابایت)"

    private var translator: NllbTranslator? = null

    override suspend fun isInstalled(src: String, tgt: String): Boolean =
        ModelStore.isNllbInstalled(appContext)

    override suspend fun install(src: String, tgt: String, onStatus: (String) -> Unit) {
        withContext(Dispatchers.IO) {
            onStatus("دانلود مدل NLLB...")
            ModelStore.downloadInApp(appContext) { p ->
                onStatus("دانلود مدل ${(p * 100).toInt()}٪")
            }
        }
    }

    override suspend fun translate(text: String, src: String, tgt: String): String =
        withContext(Dispatchers.Default) {
            val tr = translator ?: run {
                val dir: File = ModelStore.nllbDir(appContext)
                val tokenizer = SpmTokenizer(
                    modelFile = File(dir, "sentencepiece.bpe.model"),
                    langIdsFile = File(dir, "lang_ids.json")
                )
                NllbTranslator(dir, tokenizer).also { translator = it }
            }
            tr.translate(text, src, tgt)
        }

    override fun close() {
        translator?.close()
        translator = null
    }
}
