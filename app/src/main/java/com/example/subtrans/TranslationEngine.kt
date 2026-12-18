// language: Kotlin, file: TranslationEngine.kt, target: Android
package com.example.subtrans

import android.content.Context

// هر موتور ترجمه این رابط را پیاده‌سازی می‌کند
interface TranslationEngine : AutoCloseable {
    val id: String
    val title: String
    suspend fun isInstalled(src: String, tgt: String): Boolean
    suspend fun install(src: String, tgt: String, onStatus: (String) -> Unit)
    suspend fun translate(text: String, src: String, tgt: String): String
    override fun close() {}
}

// کدهای NLLB به کدهای BCP-47 که ML Kit استفاده می‌کند
val NLLB_TO_BCP47 = mapOf(
    "eng_Latn" to "en",
    "pes_Arab" to "fa",
    "arb_Arab" to "ar",
    "fra_Latn" to "fr",
    "deu_Latn" to "de",
    "spa_Latn" to "es",
    "tur_Latn" to "tr",
    "rus_Cyrl" to "ru"
)

fun createEngine(id: String, context: Context): TranslationEngine = when (id) {
    "mlkit" -> MlKitEngine()
    "nllb" -> NllbEngine(context.applicationContext)
    else -> error("موتور ناشناخته: $id")
}
