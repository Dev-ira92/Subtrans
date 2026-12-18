// language: Kotlin, file: SpmNative.kt, target: Android, JNI bridge to sentencepiece
package com.example.subtrans

// نام کلاس و متدها باید دقیقاً با نام‌های JNI در spm_jni.cpp یکی باشد
object SpmNative {
    init {
        System.loadLibrary("subtrans_spm")
    }

    external fun nativeLoad(path: String): Long
    external fun nativeEncode(handle: Long, text: String): IntArray
    external fun nativeDecode(handle: Long, ids: IntArray): String
    external fun nativeRelease(handle: Long)
}
