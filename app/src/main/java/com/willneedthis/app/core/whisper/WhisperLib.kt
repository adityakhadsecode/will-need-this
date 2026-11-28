package com.willneedthis.app.core.whisper

import android.util.Log

/** JNI surface of libwnt_whisper.so (app/src/main/cpp/whisper_jni.cpp). */
object WhisperLib {

    /** False when the native library is missing for this ABI; speech features then stay off. */
    val isAvailable: Boolean by lazy {
        runCatching { System.loadLibrary("wnt_whisper") }
            .onFailure { Log.e("WntWhisper", "Native speech library failed to load", it) }
            .isSuccess
    }

    external fun nativeInit(modelPath: String): Long

    external fun nativeFree(ctx: Long)

    external fun nativeIsMultilingual(ctx: Long): Boolean

    /** UTF-8 bytes of the transcript, or null when whisper failed. */
    external fun nativeTranscribe(
        ctx: Long,
        samples: FloatArray,
        threads: Int,
        language: String,
        translate: Boolean,
    ): ByteArray?

    external fun nativeDetectedLanguage(ctx: Long): String?

    external fun nativeSystemInfo(): String
}
