// language: Kotlin, file: SubtitleParser.kt, target: Android
package com.example.subtrans

data class Cue(val index: Int, val time: String, val text: String)

// پارس SRT و VTT. زمان‌ها همیشه با فرمت SRT (ویرگول) خروجی داده می‌شوند.
fun parseSubtitles(raw: String): List<Cue> {
    val normalized = raw
        .removePrefix("\uFEFF")
        .replace("\r\n", "\n")
        .replace("\r", "\n")

    val cues = mutableListOf<Cue>()
    var counter = 0

    for (block in normalized.split(Regex("\n\\s*\n"))) {
        val lines = block.trim().lines()
        val timeIdx = lines.indexOfFirst { it.contains("-->") }
        if (timeIdx < 0) continue

        val time = lines[timeIdx].trim()
            .replace(Regex("(\\d{2}:\\d{2}:\\d{2})\\.(\\d{3})"), "$1,$2")

        val text = lines.drop(timeIdx + 1)
            .joinToString("\n")
            .replace(Regex("<[^>]+>"), "")   // حذف تگ‌های <i> و <b> و مشابه
            .trim()

        if (text.isEmpty()) continue

        counter++
        cues += Cue(counter, time, text)
    }
    return cues
}

fun buildSrt(cues: List<Cue>): String = buildString {
    cues.forEach {
        append(it.index).append('\n')
        append(it.time).append('\n')
        append(it.text).append("\n\n")
    }
}
