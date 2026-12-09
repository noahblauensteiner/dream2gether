// JNI bridge to whisper.cpp for app.dream2gether.android.WhisperNative.
// Text comes back as UTF-8 bytes: JNI's NewStringUTF can't take every UTF-8 sequence.
#include <jni.h>
#include <string.h>
#include <android/log.h>
#include "whisper.h"

#define TAG "d2g-whisper"
#define CTX(p) ((struct whisper_context *) (intptr_t) (p))

JNIEXPORT jlong JNICALL
Java_app_dream2gether_android_WhisperNative_nativeInit(JNIEnv *env, jclass cls, jstring model_path) {
    const char *path = (*env)->GetStringUTFChars(env, model_path, NULL);
    struct whisper_context_params params = whisper_context_default_params();
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, params);
    if (ctx == NULL) __android_log_print(ANDROID_LOG_ERROR, TAG, "can't load model %s", path);
    (*env)->ReleaseStringUTFChars(env, model_path, path);
    return (jlong) (intptr_t) ctx;
}

JNIEXPORT void JNICALL
Java_app_dream2gether_android_WhisperNative_nativeFree(JNIEnv *env, jclass cls, jlong ctx) {
    if (ctx != 0) whisper_free(CTX(ctx));
}

JNIEXPORT jint JNICALL
Java_app_dream2gether_android_WhisperNative_nativeTranscribe(
        JNIEnv *env, jclass cls, jlong ctx, jfloatArray samples, jstring language, jstring prompt, jint threads) {
    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.no_context = true;
    params.n_threads = threads;

    const char *lang = (*env)->GetStringUTFChars(env, language, NULL);
    const char *hint = prompt != NULL ? (*env)->GetStringUTFChars(env, prompt, NULL) : NULL;
    params.language = lang;
    params.initial_prompt = hint;

    jsize n = (*env)->GetArrayLength(env, samples);
    jfloat *data = (*env)->GetFloatArrayElements(env, samples, NULL);
    int rc = whisper_full(CTX(ctx), params, data, n);
    (*env)->ReleaseFloatArrayElements(env, samples, data, JNI_ABORT);

    (*env)->ReleaseStringUTFChars(env, language, lang);
    if (hint != NULL) (*env)->ReleaseStringUTFChars(env, prompt, hint);
    return rc;
}

JNIEXPORT jint JNICALL
Java_app_dream2gether_android_WhisperNative_nativeSegmentCount(JNIEnv *env, jclass cls, jlong ctx) {
    return whisper_full_n_segments(CTX(ctx));
}

/** Segment start in ms (whisper counts in 10 ms steps). */
JNIEXPORT jlong JNICALL
Java_app_dream2gether_android_WhisperNative_nativeSegmentStartMs(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    return (jlong) whisper_full_get_segment_t0(CTX(ctx), i) * 10;
}

JNIEXPORT jlong JNICALL
Java_app_dream2gether_android_WhisperNative_nativeSegmentEndMs(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    return (jlong) whisper_full_get_segment_t1(CTX(ctx), i) * 10;
}

JNIEXPORT jbyteArray JNICALL
Java_app_dream2gether_android_WhisperNative_nativeSegmentText(JNIEnv *env, jclass cls, jlong ctx, jint i) {
    const char *text = whisper_full_get_segment_text(CTX(ctx), i);
    jsize len = (jsize) strlen(text);
    jbyteArray out = (*env)->NewByteArray(env, len);
    (*env)->SetByteArrayRegion(env, out, 0, len, (const jbyte *) text);
    return out;
}
