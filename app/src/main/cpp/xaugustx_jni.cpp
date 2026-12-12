// XAUGUSTX AI — JNI para llama.cpp (motor GGUF real, sin simulacion).
//
// Enlazado contra llama.cpp v1.1.1 (commit 1579b02545274244eb159d204218d8dfab37baf0,
// ver third_party/llama.cpp). Este archivo solo usa la API publica de
// include/llama.h de esa version: carga de modelo, tokenizacion del vocabulario
// del propio GGUF, decodificacion por lotes y muestreo (greedy si temp<=0,
// cadena top-k/top-p/temp en caso contrario). Nunca ejecuta codigo que venga
// de un modelo: el .gguf se trata exclusivamente como datos/pesos.
#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define TAG "XAUGUSTX-Llama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

std::mutex g_mutex;
llama_model *g_model = nullptr;
llama_context *g_ctx = nullptr;
std::atomic<bool> g_stop{false};
bool g_backend_ready = false;

void throwIllegalState(JNIEnv *env, const std::string &message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls != nullptr) {
        env->ThrowNew(cls, message.c_str());
        env->DeleteLocalRef(cls);
    }
}

std::string jstringToStd(JNIEnv *env, jstring value) {
    if (value == nullptr) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

void freeModelAndContextLocked() {
    if (g_ctx != nullptr) {
        llama_free(g_ctx);
        g_ctx = nullptr;
    }
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
    }
}

} // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_xaugustx_ai_engine_LlamaCppEngine_nativeLoadModel(
    JNIEnv *env, jobject /*thiz*/, jstring path, jint nCtx, jint nThreads) {
    std::lock_guard<std::mutex> lock(g_mutex);
    freeModelAndContextLocked();

    if (!g_backend_ready) {
        llama_backend_init();
        g_backend_ready = true;
    }

    std::string modelPath = jstringToStd(env, path);
    if (modelPath.empty()) {
        LOGE("Ruta de modelo vacia");
        return -1;
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0; // CPU-only en Android (sin Vulkan/OpenCL en esta version)

    g_model = llama_model_load_from_file(modelPath.c_str(), mparams);
    if (g_model == nullptr) {
        LOGE("llama_model_load_from_file fallo para %s", modelPath.c_str());
        return -2;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(nCtx);
    cparams.n_batch = 512;
    cparams.n_threads = nThreads;
    cparams.n_threads_batch = nThreads;
    cparams.embeddings = false;

    g_ctx = llama_init_from_model(g_model, cparams);
    if (g_ctx == nullptr) {
        LOGE("llama_init_from_model fallo");
        freeModelAndContextLocked();
        return -3;
    }

    LOGI("Modelo cargado: %s (n_ctx=%u, hilos=%d)", modelPath.c_str(),
         static_cast<unsigned>(llama_n_ctx(g_ctx)), static_cast<int>(nThreads));
    return 0;
}

JNIEXPORT void JNICALL
Java_com_xaugustx_ai_engine_LlamaCppEngine_nativeUnloadModel(JNIEnv * /*env*/, jobject /*thiz*/) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_stop.store(true);
    freeModelAndContextLocked();
    g_stop.store(false);
}

JNIEXPORT void JNICALL
Java_com_xaugustx_ai_engine_LlamaCppEngine_nativeStop(JNIEnv * /*env*/, jobject /*thiz*/) {
    g_stop.store(true);
}

JNIEXPORT jstring JNICALL
Java_com_xaugustx_ai_engine_LlamaCppEngine_nativeGenerate(
    JNIEnv *env, jobject /*thiz*/, jstring prompt, jint maxNewTokens,
    jdouble temperature, jobject callback) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_stop.store(false);

    if (g_ctx == nullptr || g_model == nullptr) {
        throwIllegalState(env, "Ningun modelo GGUF cargado en llama.cpp");
        return nullptr;
    }
    if (callback == nullptr) {
        throwIllegalState(env, "Callback de streaming nulo");
        return nullptr;
    }

    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    const std::string text = jstringToStd(env, prompt);
    const uint32_t nCtx = llama_n_ctx(g_ctx);

    // Tokenizar con el vocabulario del propio modelo (parse_special para <|im_start|> etc.).
    std::vector<llama_token> tokens;
    tokens.resize(text.size() + 64);
    int nTokens = llama_tokenize(vocab, text.data(), static_cast<int32_t>(text.size()),
                                 tokens.data(), static_cast<int32_t>(tokens.size()),
                                 /*add_special=*/false, /*parse_special=*/true);
    if (nTokens < 0) {
        tokens.resize(static_cast<size_t>(-nTokens));
        nTokens = llama_tokenize(vocab, text.data(), static_cast<int32_t>(text.size()),
                                 tokens.data(), static_cast<int32_t>(tokens.size()),
                                 /*add_special=*/false, /*parse_special=*/true);
    }
    if (nTokens <= 0) {
        throwIllegalState(env, "El prompt no produjo tokens (¿prompt vacio?)");
        return nullptr;
    }
    tokens.resize(static_cast<size_t>(nTokens));

    const int32_t maxNew = maxNewTokens > 0 ? maxNewTokens : 1;
    if (static_cast<uint32_t>(nTokens) + static_cast<uint32_t>(maxNew) > nCtx) {
        throwIllegalState(
            env,
            "Prompt demasiado largo para el contexto cargado: prompt ~" +
                std::to_string(nTokens) + " tokens + " + std::to_string(maxNew) +
                " nuevos > contexto de " + std::to_string(nCtx) +
                ". Reduce el historial o sube el contexto en Configuracion.");
        return nullptr;
    }

    // Cada generacion parte de una memoria limpia (sin reutilizar KV entre chats).
    llama_memory_clear(llama_get_memory(g_ctx), true);

    // Callback Java: com.xaugustx.ai.engine.LlamaCppEngine$TokenCallback.onToken(String)
    jclass cbClass = env->GetObjectClass(callback);
    if (cbClass == nullptr) {
        throwIllegalState(env, "No se pudo inspeccionar el callback de tokens");
        return nullptr;
    }
    jmethodID onToken = env->GetMethodID(cbClass, "onToken", "(Ljava/lang/String;)V");
    env->DeleteLocalRef(cbClass);
    if (onToken == nullptr) {
        throwIllegalState(env, "Metodo onToken(String) no encontrado en el callback");
        return nullptr;
    }

#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wdeprecated-declarations"
    // Prefill por lotes con la API clasica de lote (presente en v1.1.1, deprecada
    // en favor de llama_batch_ext/llama_process; se usa de forma deliberada y
    // contenida para minimizar superficie de adaptacion en esta version).
    const int32_t batchSize = 512;
    int32_t pos = 0;
    while (pos < nTokens) {
        int32_t chunk = batchSize;
        if (pos + chunk > nTokens) chunk = nTokens - pos;
        llama_batch batch = llama_batch_get_one(tokens.data() + pos, chunk);
        if (llama_decode(g_ctx, batch) != 0) {
            throwIllegalState(env, "llama_decode fallo durante el prefill del prompt");
            return nullptr;
        }
        pos += chunk;
    }

    // Sampler: greedy con temp<=0; si no, cadena temp + top-k + top-p + dist.
    llama_sampler *smpl = nullptr;
    if (temperature <= 0.0) {
        smpl = llama_sampler_init_greedy();
    } else {
        llama_sampler_chain_params chainParams = llama_sampler_chain_default_params();
        chainParams.no_perf = true;
        llama_sampler *chain = llama_sampler_chain_init(chainParams);
        llama_sampler_chain_add(chain, llama_sampler_init_temp(static_cast<float>(temperature)));
        llama_sampler_chain_add(chain, llama_sampler_init_top_k(40));
        llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.9f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
        smpl = chain;
    }
    if (smpl == nullptr) {
        throwIllegalState(env, "No se pudo crear el sampler de llama.cpp");
        return nullptr;
    }

    std::string accumulated;
    std::vector<char> piece(256);

    for (int32_t i = 0; i < maxNew; ++i) {
        if (g_stop.load()) break;
        llama_token id = llama_sampler_sample(smpl, g_ctx, -1);
        llama_sampler_accept(smpl, id);
        if (llama_vocab_is_eog(vocab, id)) break;

        int32_t len = llama_token_to_piece(vocab, id, piece.data(),
                                           static_cast<int32_t>(piece.size()),
                                           /*lstrip=*/0, /*special=*/true);
        if (len < 0) {
            piece.resize(static_cast<size_t>(-len));
            len = llama_token_to_piece(vocab, id, piece.data(),
                                       static_cast<int32_t>(piece.size()),
                                       /*lstrip=*/0, /*special=*/true);
        }
        if (len <= 0) continue;

        std::string fragment(piece.data(), static_cast<size_t>(len));
        accumulated += fragment;
        jstring js = env->NewStringUTF(fragment.c_str());
        if (js != nullptr) {
            env->CallVoidMethod(callback, onToken, js);
            env->DeleteLocalRef(js);
            if (env->ExceptionCheck()) {
                llama_sampler_free(smpl);
                return nullptr; // la excepcion Java ya esta propagada
            }
        }

        if (i + 1 >= maxNew) break;
        // Decodificar el token generado como siguiente paso.
        llama_token next = id;
        llama_batch batch = llama_batch_get_one(&next, 1);
        if (llama_decode(g_ctx, batch) != 0) {
            llama_sampler_free(smpl);
            throwIllegalState(env, "llama_decode fallo al generar el siguiente token");
            return nullptr;
        }
    }
    llama_sampler_free(smpl);
#pragma GCC diagnostic pop

    return env->NewStringUTF(accumulated.c_str());
}

} // extern "C"
