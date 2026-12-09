// JNI bridge to llama.cpp for app.dream2gether.llama.LlamaNative.
// One call = one chat completion, optionally forced into a JSON schema (constrained decoding).
#include <jni.h>
#include <string>
#include <vector>
#include <android/log.h>
#include "llama.h"
#include "json.h"
#include "json-schema-to-grammar.h"

#define TAG "d2g-llama"

struct Handle {
    llama_model *model;
    llama_context *ctx;
};

static void throw_java(JNIEnv *env, const std::string &message) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message.c_str());
}

static std::string from_java(JNIEnv *env, jstring s) {
    if (s == nullptr) return "";
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

/** Runs [tokens] through the model starting at [pos], in batches the context accepts. */
static bool feed(llama_context *ctx, llama_batch_ext *batch, const std::vector<llama_token> &tokens, llama_pos pos) {
    const int32_t n_batch = (int32_t) llama_n_batch(ctx);
    for (size_t start = 0; start < tokens.size(); start += n_batch) {
        const size_t end = std::min(tokens.size(), start + (size_t) n_batch);
        llama_batch_ext_clear(batch);
        for (size_t i = start; i < end; ++i) {
            const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
            const llama_pos p = pos + (llama_pos) i;
            llama_batch_ext_set_pos(batch, idx, &p);
        }
        if (end == tokens.size()) llama_batch_ext_set_output_logits(batch, (int32_t) (end - start - 1), true);
        if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch) != 0) return false;
    }
    return true;
}

extern "C" JNIEXPORT jlong JNICALL
Java_app_dream2gether_llama_LlamaNative_nativeLoad(JNIEnv *env, jclass, jstring path, jint n_ctx, jint threads) {
    static bool backend = false;
    if (!backend) { llama_backend_init(); backend = true; }
    std::string file = from_java(env, path);
    llama_model *model = llama_model_load_from_file(file.c_str(), llama_model_default_params());
    if (model == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "can't load %s", file.c_str());
        return 0;
    }
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = (uint32_t) n_ctx;
    cp.n_threads = threads;
    cp.n_threads_batch = threads;
    llama_context *ctx = llama_init_from_model(model, cp);
    if (ctx == nullptr) {
        llama_model_free(model);
        return 0;
    }
    return (jlong) (intptr_t) new Handle{model, ctx};
}

extern "C" JNIEXPORT void JNICALL
Java_app_dream2gether_llama_LlamaNative_nativeFree(JNIEnv *, jclass, jlong h) {
    auto *handle = (Handle *) (intptr_t) h;
    if (handle == nullptr) return;
    llama_free(handle->ctx);
    llama_model_free(handle->model);
    delete handle;
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_app_dream2gether_llama_LlamaNative_nativeComplete(
        JNIEnv *env, jclass, jlong h, jstring system, jstring user, jstring schema, jint max_tokens, jfloat temperature) {
    auto *handle = (Handle *) (intptr_t) h;
    const llama_vocab *vocab = llama_model_get_vocab(handle->model);
    llama_memory_clear(llama_get_memory(handle->ctx), true);

    // Prompt in the model's own chat format.
    std::string sys = from_java(env, system), usr = from_java(env, user);
    llama_chat_message messages[] = {{"system", sys.c_str()}, {"user", usr.c_str()}};
    const char *tmpl = llama_model_chat_template(handle->model, nullptr);
    std::vector<char> buf(2 * (sys.size() + usr.size()) + 1024);
    int32_t n = llama_chat_apply_template(tmpl, messages, 2, true, buf.data(), (int32_t) buf.size());
    if (n > (int32_t) buf.size()) {
        buf.resize(n);
        n = llama_chat_apply_template(tmpl, messages, 2, true, buf.data(), (int32_t) buf.size());
    }
    if (n < 0) { throw_java(env, "The model has no chat template llama.cpp knows"); return nullptr; }
    std::string prompt(buf.data(), n);

    int32_t count = -llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), nullptr, 0, true, true);
    std::vector<llama_token> tokens(count);
    llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), tokens.data(), count, true, true);
    if ((uint32_t) (count + max_tokens) > llama_n_ctx(handle->ctx)) {
        throw_java(env, "The chat is too long for the model's context");
        return nullptr;
    }

    llama_sampler *smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (schema != nullptr) {
        std::string grammar;
        try {
            grammar = json_schema_to_grammar(common_json::parse(from_java(env, schema)));
        } catch (const std::exception &e) {
            llama_sampler_free(smpl);
            throw_java(env, std::string("Bad JSON schema: ") + e.what());
            return nullptr;
        }
        llama_sampler *g = llama_sampler_init_grammar(vocab, grammar.c_str(), "root");
        if (g == nullptr) { llama_sampler_free(smpl); throw_java(env, "Grammar didn't parse"); return nullptr; }
        llama_sampler_chain_add(smpl, g);
    }
    if (temperature > 0) {
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    }

    llama_batch_ext *batch = llama_batch_ext_init(handle->ctx);
    std::string out;
    bool ok = feed(handle->ctx, batch, tokens, 0);
    llama_pos pos = (llama_pos) tokens.size();
    for (int i = 0; ok && i < max_tokens; ++i) {
        llama_token t = llama_sampler_sample(smpl, handle->ctx, -1);
        if (llama_vocab_is_eog(vocab, t)) break;
        char piece[256];
        int32_t len = llama_token_to_piece(vocab, t, piece, sizeof(piece), 0, false);
        if (len > 0) out.append(piece, len);
        ok = feed(handle->ctx, batch, {t}, pos++);
    }
    llama_batch_ext_free(batch);
    llama_sampler_free(smpl);
    if (!ok) { throw_java(env, "The model stopped with an error"); return nullptr; }

    jbyteArray result = env->NewByteArray((jsize) out.size());
    env->SetByteArrayRegion(result, 0, (jsize) out.size(), (const jbyte *) out.data());
    return result;
}
