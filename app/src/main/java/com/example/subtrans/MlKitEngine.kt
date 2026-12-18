// language: Kotlin, file: MlKitEngine.kt, target: Android, ML Kit Translate
package com.example.subtrans

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

class MlKitEngine : TranslationEngine {
    override val id = "mlkit"
    override val title = "ML Kit (گوگل): سریع و سبک"

    private var current: Translator? = null
    private var currentPair = ""

    private fun tag(nllbCode: String): String =
        NLLB_TO_BCP47[nllbCode] ?: error("زبان پشتیبانی نمی‌شود: $nllbCode")

    private fun translatorFor(src: String, tgt: String): Translator {
        val key = "$src>$tgt"
        if (key != currentPair) {
            current?.close()
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.fromLanguageTag(tag(src))!!)
                .setTargetLanguage(TranslateLanguage.fromLanguageTag(tag(tgt))!!)
                .build()
            current = Translation.getClient(options)
            currentPair = key
        }
        return current!!
    }

    override suspend fun isInstalled(src: String, tgt: String): Boolean {
        val downloaded = RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java)
            .await()
            .map { it.language }
            .toSet()
        return tag(src) in downloaded && tag(tgt) in downloaded
    }

    override suspend fun install(src: String, tgt: String, onStatus: (String) -> Unit) {
        onStatus("دانلود مدل ML Kit...")
        translatorFor(src, tgt)
            .downloadModelIfNeeded(DownloadConditions.Builder().build())
            .await()
    }

    override suspend fun translate(text: String, src: String, tgt: String): String =
        translatorFor(src, tgt).translate(text).await()

    override fun close() {
        current?.close()
        current = null
        currentPair = ""
    }
}
