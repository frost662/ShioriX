// JNI bridge between Kotlin (app.shiorix.mobile.ai.LlamaNative) and llama.cpp.
// Only llama.h is used. Calls must be serialized by the caller: one context is not thread-safe.
#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <string>
#include <vector>
#include <unistd.h>
#include "llama.h"

#define TAG "ShioriAI"

namespace {

struct Engine {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    // Tokens currently held in the context's memory, in order. Kept so the next call can reuse the matching prefix.
    std::vector<llama_token> cached;
};

void log_callback(enum ggml_log_level level, const char *text, void *) {
    const int prio = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
                   : level == GGML_LOG_LEVEL_WARN  ? ANDROID_LOG_WARN
                                                    : ANDROID_LOG_INFO;
    __android_log_print(prio, TAG, "%s", text);
}

std::string to_std(JNIEnv *env, jstring s) {
    if (!s) return "";
    const char *chars = env->GetStringUTFChars(s, nullptr);
    std::string out(chars);
    env->ReleaseStringUTFChars(s, chars);
    return out;
}

// Removes a leading <think>...</think> block that some chat models emit before the answer.
std::string strip_thinking(std::string text) {
    const std::string open = "<think>", close = "</think>";
    const auto start = text.find(open);
    const auto end = text.find(close);
    if (start != std::string::npos && end != std::string::npos && end > start) {
        text.erase(start, end + close.size() - start);
    }
    const auto first = text.find_first_not_of(" \n\r\t");
    const auto last = text.find_last_not_of(" \n\r\t");
    return first == std::string::npos ? "" : text.substr(first, last - first + 1);
}

// Builds the prompt with the model's own chat template when it has one, else a plain fallback.
bool build_prompt(const llama_model *model, const std::string &system, const std::string &user, std::string &prompt) {
    const char *tmpl = llama_model_chat_template(model, nullptr);
    if (tmpl) {
        std::vector<llama_chat_message> messages;
        if (!system.empty()) messages.push_back({"system", system.c_str()});
        messages.push_back({"user", user.c_str()});
        std::vector<char> buf(8192);
        int32_t n = llama_chat_apply_template(tmpl, messages.data(), messages.size(), true, buf.data(), buf.size());
        if (n > (int32_t) buf.size()) {
            buf.resize(n + 1);
            n = llama_chat_apply_template(tmpl, messages.data(), messages.size(), true, buf.data(), buf.size());
        }
        if (n > 0) {
            prompt.assign(buf.data(), n);
            return true;
        }
    }
    prompt = (system.empty() ? "" : system + "\n\n") + user;
    return false;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_app_shiorix_mobile_ai_LlamaNative_nativeLoad(JNIEnv *env, jobject, jstring jpath, jint threads, jint nCtx) {
    static bool backend_ready = false;
    if (!backend_ready) {
        llama_log_set(log_callback, nullptr);
        llama_backend_init();
        backend_ready = true;
    }

    const std::string path = to_std(env, jpath);
    llama_model_params mparams = llama_model_default_params();
    // Weights are memory-mapped by default in this llama.cpp version.
    llama_model *model = llama_model_load_from_file(path.c_str(), mparams);
    if (!model) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "Could not load model %s", path.c_str());
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = nCtx;
    cparams.n_batch = 512;
    cparams.n_ubatch = 512;
    cparams.n_threads = threads;
    cparams.n_threads_batch = threads;
    llama_context *ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        llama_model_free(model);
        return 0;
    }
    return reinterpret_cast<jlong>(new Engine{model, ctx});
}

extern "C" JNIEXPORT void JNICALL
Java_app_shiorix_mobile_ai_LlamaNative_nativeFree(JNIEnv *, jobject, jlong handle) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    if (!engine) return;
    llama_free(engine->ctx);
    llama_model_free(engine->model);
    delete engine;
}

/** Returns the translation, or an empty string if generation failed. Greedy decoding, so the same input gives the same output. */
extern "C" JNIEXPORT jstring JNICALL
Java_app_shiorix_mobile_ai_LlamaNative_nativeGenerate(JNIEnv *env, jobject, jlong handle, jstring jsystem, jstring juser, jint maxTokens) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    if (!engine) return env->NewStringUTF("");

    const llama_vocab *vocab = llama_model_get_vocab(engine->model);
    const std::string system = to_std(env, jsystem);
    const std::string user = to_std(env, juser);

    std::string prompt;
    const bool templated = build_prompt(engine->model, system, user, prompt);

    // A chat template already starts the text with its own special tokens, so don't add BOS twice.
    const bool add_special = !templated;
    int32_t n_prompt = -llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), nullptr, 0, add_special, true);
    if (n_prompt <= 0) return env->NewStringUTF("");
    std::vector<llama_token> tokens(n_prompt);
    if (llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), tokens.data(), (int32_t) tokens.size(), add_special, true) < 0) {
        return env->NewStringUTF("");
    }

    const int n_ctx = (int) llama_n_ctx(engine->ctx);
    if ((int) tokens.size() + maxTokens > n_ctx) {
        __android_log_print(ANDROID_LOG_WARN, TAG, "Text too long for the context (%zu tokens)", tokens.size());
        return env->NewStringUTF("");
    }

    auto mem = llama_get_memory(engine->ctx);

    // Keep the part of the cache that matches this prompt. The system prompt and chat template repeat on every
    // call, so only the new text has to be processed. Some models (recurrent ones) can't drop part of the cache;
    // for those, or when nothing matches, start again from empty.
    size_t reuse = 0;
    const size_t limit = std::min(tokens.size(), engine->cached.size());
    while (reuse < limit && tokens[reuse] == engine->cached[reuse]) reuse++;
    if (reuse >= tokens.size()) reuse = tokens.size() - 1; // always process at least one token, to get logits
    if (reuse == 0 || !llama_memory_seq_rm(mem, 0, (llama_pos) reuse, -1)) {
        llama_memory_clear(mem, true);
        reuse = 0;
    }
    engine->cached.assign(tokens.begin(), tokens.begin() + reuse);

    // Prompt in chunks no bigger than the batch size.
    const int chunk = 512;
    for (size_t pos = reuse; pos < tokens.size(); pos += chunk) {
        const int n = (int) std::min<size_t>(chunk, tokens.size() - pos);
        llama_batch batch = llama_batch_get_one(tokens.data() + pos, n);
        if (llama_decode(engine->ctx, batch) != 0) {
            engine->cached.clear();
            llama_memory_clear(mem, true);
            return env->NewStringUTF("");
        }
        engine->cached.insert(engine->cached.end(), tokens.begin() + pos, tokens.begin() + pos + n);
    }

    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_greedy());

    std::string out;
    for (int i = 0; i < maxTokens; i++) {
        const llama_token id = llama_sampler_sample(sampler, engine->ctx, -1);
        if (llama_vocab_is_eog(vocab, id)) break;

        char piece[256];
        int32_t n = llama_token_to_piece(vocab, id, piece, sizeof(piece), 0, false);
        if (n < 0) {
            std::vector<char> big(-n);
            n = llama_token_to_piece(vocab, id, big.data(), (int32_t) big.size(), 0, false);
            if (n > 0) out.append(big.data(), n);
        } else if (n > 0) {
            out.append(piece, n);
        }

        llama_batch next = llama_batch_get_one(const_cast<llama_token *>(&id), 1);
        if (llama_decode(engine->ctx, next) != 0) {
            engine->cached.clear();
            llama_memory_clear(mem, true);
            break;
        }
        engine->cached.push_back(id);
    }
    llama_sampler_free(sampler);

    return env->NewStringUTF(strip_thinking(out).c_str());
}
