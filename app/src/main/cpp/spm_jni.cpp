// language: C++17, file: app/src/main/cpp/spm_jni.cpp, target: Android arm64-v8a, JNI
// توکنایزر NLLB: شناسه‌های SentencePiece با آفست fairseq (+1) ذخیره می‌شوند.
// توکن‌های ویژه: <s>=0  <pad>=1  </s>=2  <unk>=3
#include <jni.h>
#include <android/log.h>
#include <exception>
#include <string>
#include <vector>
#include <sentencepiece_processor.h>

namespace {

constexpr int kFairseqOffset = 1;
constexpr int kUnkFairseq = 3;

sentencepiece::SentencePieceProcessor* asProcessor(jlong handle) {
    return reinterpret_cast<sentencepiece::SentencePieceProcessor*>(handle);
}

void throwIllegalState(JNIEnv* env, const std::string& msg) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls) env->ThrowNew(cls, msg.c_str());
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_example_subtrans_SpmNative_nativeLoad(JNIEnv* env, jobject, jstring jpath) {
    const char* path = env->GetStringUTFChars(jpath, nullptr);
    auto* sp = new sentencepiece::SentencePieceProcessor();
    const auto status = sp->Load(path);
    env->ReleaseStringUTFChars(jpath, path);

    if (!status.ok()) {
        delete sp;
        throwIllegalState(env, "بارگذاری sentencepiece.bpe.model ناموفق بود: " + status.ToString());
        return 0;
    }
    __android_log_print(ANDROID_LOG_INFO, "subtrans_spm",
                        "sentencepiece loaded, pieces=%d", sp->GetPieceSize());
    return reinterpret_cast<jlong>(sp);
}

JNIEXPORT jintArray JNICALL
Java_com_example_subtrans_SpmNative_nativeEncode(JNIEnv* env, jobject, jlong handle, jstring jtext) {
    auto* sp = asProcessor(handle);
    if (!sp) {
        throwIllegalState(env, "توکنایزر آزاد شده است.");
        return nullptr;
    }

    const char* text = env->GetStringUTFChars(jtext, nullptr);
    std::vector<int> spIds;
    try {
        spIds = sp->EncodeAsIds(std::string(text));
    } catch (const std::exception& e) {
        env->ReleaseStringUTFChars(jtext, text);
        throwIllegalState(env, std::string("encode ناموفق بود: ") + e.what());
        return nullptr;
    }
    env->ReleaseStringUTFChars(jtext, text);

    std::vector<jint> out;
    out.reserve(spIds.size());
    for (int id : spIds) {
        // id == 0 در SentencePiece همان <unk> است
        out.push_back(id == 0 ? kUnkFairseq : id + kFairseqOffset);
    }

    jintArray arr = env->NewIntArray(static_cast<jsize>(out.size()));
    if (arr && !out.empty()) {
        env->SetIntArrayRegion(arr, 0, static_cast<jsize>(out.size()), out.data());
    }
    return arr;
}

JNIEXPORT jstring JNICALL
Java_com_example_subtrans_SpmNative_nativeDecode(JNIEnv* env, jobject, jlong handle, jintArray jids) {
    auto* sp = asProcessor(handle);
    if (!sp) {
        throwIllegalState(env, "توکنایزر آزاد شده است.");
        return nullptr;
    }

    const jsize n = env->GetArrayLength(jids);
    std::vector<jint> ids(n);
    env->GetIntArrayRegion(jids, 0, n, ids.data());

    const int pieceSize = sp->GetPieceSize();
    std::vector<int> spIds;
    spIds.reserve(n);
    for (jint f : ids) {
        // توکن‌های ویژه و شناسه‌ی زبان‌ها (خارج از واژگان SentencePiece) حذف می‌شوند
        if (f <= kUnkFairseq) continue;
        const int spId = f - kFairseqOffset;
        if (spId < 0 || spId >= pieceSize) continue;
        spIds.push_back(spId);
    }

    std::string out;
    try {
        out = sp->DecodeIds(spIds);
    } catch (const std::exception& e) {
        throwIllegalState(env, std::string("decode ناموفق بود: ") + e.what());
        return nullptr;
    }
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT void JNICALL
Java_com_example_subtrans_SpmNative_nativeRelease(JNIEnv*, jobject, jlong handle) {
    delete asProcessor(handle);
}

}  // extern "C"
