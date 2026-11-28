// JNI bridge between Kotlin (com.willneedthis.app.core.whisper.WhisperLib) and whisper.cpp.
// Text is returned as raw UTF-8 bytes: NewStringUTF expects *modified* UTF-8 and aborts
// on the 4-byte sequences / split code points whisper can emit.

#include <jni.h>
#include <android/log.h>

#include <string>
#include <vector>

#include "whisper.h"

#define WNT_TAG "WntWhisper"

namespace {

void wnt_log(enum ggml_log_level level, const char *text, void * /*user_data*/) {
    if (level >= GGML_LOG_LEVEL_WARN && text != nullptr) {
        __android_log_write(ANDROID_LOG_WARN, WNT_TAG, text);
    }
}

std::string to_std_string(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    std::string out(chars != nullptr ? chars : "");
    if (chars != nullptr) env->ReleaseStringUTFChars(value, chars);
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeInit(JNIEnv *env, jobject /*thiz*/, jstring model_path) {
    whisper_log_set(wnt_log, nullptr);
    const std::string path = to_std_string(env, model_path);
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path.c_str(), params);
    if (ctx == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, WNT_TAG, "Failed to load model: %s", path.c_str());
    }
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeFree(JNIEnv * /*env*/, jobject /*thiz*/, jlong ctx_ptr) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctx_ptr);
    if (ctx != nullptr) whisper_free(ctx);
}

JNIEXPORT jboolean JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeIsMultilingual(JNIEnv * /*env*/, jobject /*thiz*/, jlong ctx_ptr) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctx_ptr);
    return (ctx != nullptr && whisper_is_multilingual(ctx) != 0) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jbyteArray JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeTranscribe(
        JNIEnv *env, jobject /*thiz*/, jlong ctx_ptr, jfloatArray samples,
        jint threads, jstring language, jboolean translate) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctx_ptr);
    if (ctx == nullptr || samples == nullptr) return nullptr;

    const jsize count = env->GetArrayLength(samples);
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(samples, 0, count, pcm.data());

    const std::string lang = to_std_string(env, language);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads > 0 ? threads : 4;
    params.translate = translate == JNI_TRUE;
    params.language = lang.empty() ? "auto" : lang.c_str();
    params.detect_language = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.single_segment = false;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;

    if (whisper_full(ctx, params, pcm.data(), static_cast<int>(pcm.size())) != 0) {
        __android_log_write(ANDROID_LOG_ERROR, WNT_TAG, "whisper_full failed");
        return nullptr;
    }

    std::string text;
    const int segments = whisper_full_n_segments(ctx);
    for (int i = 0; i < segments; ++i) {
        const char *segment = whisper_full_get_segment_text(ctx, i);
        if (segment != nullptr) text += segment;
    }

    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    if (out != nullptr && !text.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()),
                                reinterpret_cast<const jbyte *>(text.data()));
    }
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeDetectedLanguage(JNIEnv *env, jobject /*thiz*/, jlong ctx_ptr) {
    auto *ctx = reinterpret_cast<whisper_context *>(ctx_ptr);
    if (ctx == nullptr) return nullptr;
    const int lang_id = whisper_full_lang_id(ctx);
    const char *lang = lang_id >= 0 ? whisper_lang_str(lang_id) : nullptr;
    return lang != nullptr ? env->NewStringUTF(lang) : nullptr;
}

JNIEXPORT jstring JNICALL
Java_com_willneedthis_app_core_whisper_WhisperLib_nativeSystemInfo(JNIEnv *env, jobject /*thiz*/) {
    const char *info = whisper_print_system_info();
    return env->NewStringUTF(info != nullptr ? info : "");
}

}  // extern "C"
