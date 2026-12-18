// language: Kotlin, file: NllbTranslator.kt, target: Android, ONNX Runtime (CPU, int8)
package com.example.subtrans

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer

class NllbTranslator(
    modelDir: File,
    private val tokenizer: Tokenizer,
    threads: Int = Runtime.getRuntime().availableProcessors().coerceAtMost(4)
) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads) }
    private val encoder: OrtSession = env.createSession(File(modelDir, "encoder_model.onnx").path, opts)
    private val decoder: OrtSession = env.createSession(File(modelDir, "decoder_model.onnx").path, opts)

    /** ترجمه یک جمله. srcLang مثل "eng_Latn" و tgtLang مثل "pes_Arab" است. */
    fun translate(text: String, srcLang: String, tgtLang: String): String {
        val srcId = tokenizer.tokenId(srcLang)
        val tgtId = tokenizer.tokenId(tgtLang)

        // ورودی encoder: [زبان مبدأ] توکن‌ها [</s>]
        val inputIds = intArrayOf(srcId) + tokenizer.encode(text) + EOS
        val mask = IntArray(inputIds.size) { 1 }

        // decoder_start = </s>، سپس زبان مقصد
        val generated = mutableListOf(EOS, tgtId)

        makeTensor(inputIds).use { idsT ->
            makeTensor(mask).use { maskT ->
                encoder.run(mapOf("input_ids" to idsT, "attention_mask" to maskT)).use { enc ->
                    val hidden = enc[0] as OnnxTensor
                    while (generated.size < MAX_NEW_TOKENS) {
                        val next = nextToken(generated.toIntArray(), mask, hidden)
                        if (next == EOS) break
                        generated += next
                    }
                }
            }
        }

        // حذف دو توکن ابتدایی (decoder_start و زبان مقصد)
        return tokenizer.decode(generated.drop(2).toIntArray()).trim()
    }

    private fun nextToken(generated: IntArray, mask: IntArray, hidden: OnnxTensor): Int {
        makeTensor(generated).use { decIds ->
            makeTensor(mask).use { encMask ->
                decoder.run(
                    mapOf(
                        "input_ids" to decIds,
                        "encoder_attention_mask" to encMask,
                        "encoder_hidden_states" to hidden
                    )
                ).use { out ->
                    val logits = out[0] as OnnxTensor
                    val shape = logits.info.shape          // [1, seq, vocab]
                    val seq = shape[1].toInt()
                    val vocab = shape[2].toInt()
                    val buf = logits.floatBuffer
                    val offset = (seq - 1) * vocab         // آخرین موقعیت زمانی

                    var best = 0
                    var bestVal = Float.NEGATIVE_INFINITY
                    for (v in 0 until vocab) {
                        val x = buf.get(offset + v)
                        if (x > bestVal) {
                            bestVal = x
                            best = v
                        }
                    }
                    return best
                }
            }
        }
    }

    private fun makeTensor(values: IntArray): OnnxTensor {
        val longs = LongArray(values.size) { values[it].toLong() }
        return OnnxTensor.createTensor(
            env,
            LongBuffer.wrap(longs),
            longArrayOf(1, values.size.toLong())
        )
    }

    override fun close() {
        encoder.close()
        decoder.close()
        tokenizer.close()
    }

    private companion object {
        const val EOS = 2            // </s> در NLLB
        const val MAX_NEW_TOKENS = 256
    }
}
