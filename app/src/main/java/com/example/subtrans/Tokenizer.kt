// language: Kotlin, file: Tokenizer.kt, target: Android
package com.example.subtrans

interface Tokenizer : AutoCloseable {
    fun encode(text: String): IntArray
    fun decode(ids: IntArray): String
    fun tokenId(token: String): Int
    override fun close() {}
}
