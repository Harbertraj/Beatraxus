#include <jni.h>
#include <atomic>
#include <cstdio>
#include <string>
#include "whisper.h"

// Added to whisper.cpp by patch_abort.cmake.
extern thread_local ggml_abort_callback beatraxus_abort_callback;
extern thread_local void *beatraxus_abort_data;

namespace {

struct Engine {
    whisper_context *ctx = nullptr;
    std::atomic<bool> abort{false};
    std::atomic<int> progress{0};
};

bool shouldAbort(void *data) { return static_cast<Engine *>(data)->abort.load(); }

void appendEscaped(std::string &out, const char *text) {
    for (const char *p = text; *p; ++p) {
        const unsigned char c = static_cast<unsigned char>(*p);
        if (c == '"' || c == '\\') { out += '\\'; out += *p; }
        else if (c < 0x20) out += ' ';
        else out += *p;
    }
}

void onProgress(whisper_context *, whisper_state *, int progress, void *data) {
    static_cast<Engine *>(data)->progress = progress;
}

}  // namespace

#define JNI_FN(name) Java_com_beatraxus_app_subtitles_generate_WhisperNative_##name

extern "C" JNIEXPORT jlong JNICALL JNI_FN(load)(JNIEnv *env, jobject, jstring path) {
    const char *chars = env->GetStringUTFChars(path, nullptr);
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(chars, params);
    env->ReleaseStringUTFChars(path, chars);
    if (!ctx) return 0;
    auto *engine = new Engine();
    engine->ctx = ctx;
    return reinterpret_cast<jlong>(engine);
}

extern "C" JNIEXPORT jint JNICALL JNI_FN(progress)(JNIEnv *, jobject, jlong handle) {
    return reinterpret_cast<Engine *>(handle)->progress.load();
}

extern "C" JNIEXPORT void JNICALL JNI_FN(resetAbort)(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<Engine *>(handle)->abort = false;
}

extern "C" JNIEXPORT void JNICALL JNI_FN(abort)(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<Engine *>(handle)->abort = true;
}

extern "C" JNIEXPORT void JNICALL JNI_FN(free)(JNIEnv *, jobject, jlong handle) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    whisper_free(engine->ctx);
    delete engine;
}

// Returns UTF-8 JSON in the same shape as the online service (verbose_json), or null on failure or abort.
// Bytes, not a Java string: a token can end in the middle of a character, which NewStringUTF does not accept.
extern "C" JNIEXPORT jbyteArray JNICALL JNI_FN(transcribe)(
        JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring language, jint threads) {
    auto *engine = reinterpret_cast<Engine *>(handle);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.translate = false;
    params.no_context = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.token_timestamps = true;
    params.max_len = 84;
    params.split_on_word = true;
    params.abort_callback = shouldAbort;
    params.abort_callback_user_data = engine;
    // A part with music or noise is otherwise decoded up to six times with five decoders each.
    params.greedy.best_of = 2;
    params.temperature_inc = 0.4f;
    engine->progress = 0;
    params.progress_callback = onProgress;
    params.progress_callback_user_data = engine;

    std::string lang = "auto";
    if (language) {
        const char *chars = env->GetStringUTFChars(language, nullptr);
        if (whisper_lang_id(chars) >= 0) lang = chars;
        env->ReleaseStringUTFChars(language, chars);
    }
    params.language = lang.c_str();

    const jsize count = env->GetArrayLength(samples);
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    beatraxus_abort_callback = shouldAbort;
    beatraxus_abort_data = engine;
    const int result = whisper_full(engine->ctx, params, data, count);
    beatraxus_abort_callback = nullptr;
    beatraxus_abort_data = nullptr;
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
    if (result != 0) return nullptr;

    std::string json = "{\"language\":\"";
    const int langId = whisper_full_lang_id(engine->ctx);
    if (langId >= 0) json += whisper_lang_str_full(langId);
    json += "\",\"segments\":[";
    const int n = whisper_full_n_segments(engine->ctx);
    char numbers[128];
    for (int i = 0; i < n; ++i) {
        // The mean log probability of the text tokens: with no_speech_prob it marks text invented over music or noise.
        double logprob = 0.0;
        int textTokens = 0;
        for (int t = 0; t < whisper_full_n_tokens(engine->ctx, i); ++t) {
            const whisper_token_data token = whisper_full_get_token_data(engine->ctx, i, t);
            if (token.id >= whisper_token_eot(engine->ctx)) continue;
            logprob += token.plog;
            ++textTokens;
        }
        if (textTokens > 0) logprob /= textTokens;
        // Segment times are in units of 10 ms.
        snprintf(numbers, sizeof(numbers), "%s{\"start\":%.2f,\"end\":%.2f,\"no_speech_prob\":%.3f,\"avg_logprob\":%.3f,\"text\":\"",
                 i ? "," : "",
                 whisper_full_get_segment_t0(engine->ctx, i) / 100.0,
                 whisper_full_get_segment_t1(engine->ctx, i) / 100.0,
                 whisper_full_get_segment_no_speech_prob(engine->ctx, i),
                 logprob);
        json += numbers;
        appendEscaped(json, whisper_full_get_segment_text(engine->ctx, i));
        json += "\"}";
    }
    json += "]}";

    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(json.size()));
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(json.size()),
                            reinterpret_cast<const jbyte *>(json.data()));
    return bytes;
}
