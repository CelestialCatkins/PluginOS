// PluginOS WAMR JNI 桥
// 约束（开发者文档 §5.2）：无系统调用（不启用 WASI）、64MB、单次执行 200ms 看门狗。
#include <jni.h>
#include <string>
#include <atomic>
#include <thread>
#include <chrono>
#include <cstring>
#include <android/log.h>
#include "wasm_export.h"

#define TAG "PluginOS-Wamr"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

namespace {

struct InstanceCtx {
    wasm_module_t module = nullptr;
    wasm_module_inst_t instance = nullptr;
    wasm_exec_env_t exec_env = nullptr;
    jobject bridge = nullptr;      // WamrBridge 全局引用
    std::string plugin_id;
    std::atomic<bool> finished{false};
    std::atomic<bool> timed_out{false};
};

JavaVM *g_vm = nullptr;

std::string jstr(JNIEnv *env, jstring s) {
    if (!s) return "";
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string r(c ? c : "");
    if (c) env->ReleaseStringUTFChars(s, c);
    return r;
}

// ---- 宿主导入函数：插件唯一的外部通道，全部回到 Kotlin 网关 ----

// host_emit_state(ptr, len)：插件把 STATE_SYNC payload JSON 写到线性内存后调用
void host_emit_state(wasm_exec_env_t env, int32_t ptr, int32_t len) {
    auto *ctx = static_cast<InstanceCtx *>(wasm_runtime_get_exec_env_user_data(env));
    if (!ctx || len <= 0 || len > 512 * 1024) return;
    char *native = static_cast<char *>(wasm_runtime_addr_app_to_native(ctx->instance, ptr));
    if (!native) return;
    std::string json(native, static_cast<size_t>(len));

    JNIEnv *jenv = nullptr;
    bool attached = false;
    if (g_vm->GetEnv(reinterpret_cast<void **>(&jenv), JNI_VERSION_1_6) != JNI_OK) {
        g_vm->AttachCurrentThread(&jenv, nullptr);
        attached = true;
    }
    jmethodID mid = jenv->GetMethodID(
        jenv->GetObjectClass(ctx->bridge), "onEmitState", "(Ljava/lang/String;Ljava/lang/String;)V");
    jstring jpid = jenv->NewStringUTF(ctx->plugin_id.c_str());
    jstring jjson = jenv->NewStringUTF(json.c_str());
    jenv->CallVoidMethod(ctx->bridge, mid, jpid, jjson);
    jenv->DeleteLocalRef(jpid);
    jenv->DeleteLocalRef(jjson);
    if (attached) g_vm->DetachCurrentThread();
}

// host_call_capability(reqPtr, reqLen, respPtr, respCap) -> 写入响应长度
int32_t host_call_capability(wasm_exec_env_t env, int32_t req_ptr, int32_t req_len,
                             int32_t resp_ptr, int32_t resp_cap) {
    auto *ctx = static_cast<InstanceCtx *>(wasm_runtime_get_exec_env_user_data(env));
    if (!ctx || req_len <= 0 || req_len > 64 * 1024) return -1;
    char *req = static_cast<char *>(wasm_runtime_addr_app_to_native(ctx->instance, req_ptr));
    if (!req) return -1;
    std::string request(req, static_cast<size_t>(req_len));

    JNIEnv *jenv = nullptr;
    bool attached = false;
    if (g_vm->GetEnv(reinterpret_cast<void **>(&jenv), JNI_VERSION_1_6) != JNI_OK) {
        g_vm->AttachCurrentThread(&jenv, nullptr);
        attached = true;
    }
    jmethodID mid = jenv->GetMethodID(
        jenv->GetObjectClass(ctx->bridge), "onCallCapability",
        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
    jstring jpid = jenv->NewStringUTF(ctx->plugin_id.c_str());
    jstring jreq = jenv->NewStringUTF(request.c_str());
    auto jresp = (jstring)jenv->CallObjectMethod(ctx->bridge, mid, jpid, jreq);
    std::string response = jstr(jenv, jresp);
    jenv->DeleteLocalRef(jpid);
    jenv->DeleteLocalRef(jreq);
    if (jresp) jenv->DeleteLocalRef(jresp);
    if (attached) g_vm->DetachCurrentThread();

    int32_t n = std::min<int32_t>(static_cast<int32_t>(response.size()), resp_cap);
    char *resp = static_cast<char *>(wasm_runtime_addr_app_to_native(ctx->instance, resp_ptr));
    if (!resp) return -1;
    memcpy(resp, response.data(), static_cast<size_t>(n));
    return n;
}

NativeSymbol g_symbols[] = {
    {"host_emit_state", reinterpret_cast<void *>(host_emit_state), "(ii)", nullptr},
    {"host_call_capability", reinterpret_cast<void *>(host_call_capability), "(iiii)i", nullptr},
};

} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    g_vm = vm;
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_com_pluginos_host_wasm_WamrBridge_nativeInit(JNIEnv *, jobject) {
    RuntimeInitArgs args;
    memset(&args, 0, sizeof(args));
    args.mem_alloc_type = Alloc_With_System_Allocator;
    args.running_mode = Mode_AOT;             // AOT 优先，未命中缓存回退解释器
    args.n_native_symbols = sizeof(g_symbols) / sizeof(g_symbols[0]);
    args.native_module_name = "env";
    args.native_symbols = g_symbols;
    if (!wasm_runtime_full_init(&args)) {
        // AOT 不可用时退回快速解释器
        args.running_mode = Mode_Interp;
        wasm_runtime_full_init(&args);
    }
    LOGI("WAMR initialized");
}

JNIEXPORT jlong JNICALL
Java_com_pluginos_host_wasm_WamrBridge_nativeLoad(
    JNIEnv *env, jobject bridge, jbyteArray module_bytes, jlong memory_max, jbyteArray err_buf) {
    jsize size = env->GetArrayLength(module_bytes);
    std::string buf(static_cast<size_t>(size), '\0');
    env->GetByteArrayRegion(module_bytes, 0, size, reinterpret_cast<jbyte *>(buf.data()));

    char error[256] = {0};
    // wasm_runtime_load 同时接受 .wasm 与 .aot 产物
    wasm_module_t module = wasm_runtime_load(
        reinterpret_cast<uint8_t *>(buf.data()), static_cast<uint32_t>(size), error, sizeof(error));
    if (!module) {
        env->SetByteArrayRegion(err_buf, 0, std::min<jsize>(256, env->GetArrayLength(err_buf)),
                                reinterpret_cast<const jbyte *>(error));
        return 0;
    }
    wasm_module_inst_t instance = wasm_runtime_instantiate(
        module, 64 * 1024, static_cast<uint32_t>(memory_max), error, sizeof(error));
    if (!instance) {
        wasm_runtime_unload(module);
        env->SetByteArrayRegion(err_buf, 0, std::min<jsize>(256, env->GetArrayLength(err_buf)),
                                reinterpret_cast<const jbyte *>(error));
        return 0;
    }
    wasm_exec_env_t exec_env = wasm_runtime_create_exec_env(instance, 64 * 1024);
    if (!exec_env) {
        wasm_runtime_deinstantiate(instance);
        wasm_runtime_unload(module);
        return 0;
    }
    auto *ctx = new InstanceCtx();
    ctx->module = module;
    ctx->instance = instance;
    ctx->exec_env = exec_env;
    ctx->bridge = env->NewGlobalRef(bridge);
    wasm_runtime_set_exec_env_user_data(exec_env, ctx);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT jstring JNICALL
Java_com_pluginos_host_wasm_WamrBridge_nativeCall(
    JNIEnv *env, jobject, jlong ptr, jstring plugin_id, jstring function, jstring arg, jlong timeout_ms) {
    auto *ctx = reinterpret_cast<InstanceCtx *>(ptr);
    if (!ctx) return nullptr;
    ctx->plugin_id = jstr(env, plugin_id);
    ctx->finished = false;
    ctx->timed_out = false;

    std::string fn = jstr(env, function);
    std::string a = jstr(env, arg);
    wasm_function_inst_t func = wasm_runtime_lookup_function(ctx->instance, fn.c_str());
    if (!func) return env->NewStringUTF("__ERROR__function not found");

    // 200ms 看门狗：超时终止执行环境（开发者文档 §3.6）
    std::thread watchdog([ctx, timeout_ms]() {
        auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(timeout_ms);
        while (!ctx->finished.load()) {
            if (std::chrono::steady_clock::now() >= deadline) {
                ctx->timed_out = true;
                wasm_runtime_terminate(ctx->exec_env);
                return;
            }
            std::this_thread::sleep_for(std::chrono::milliseconds(2));
        }
    });

    uint32_t argv[1] = {0};
    bool has_arg = !a.empty();
    if (has_arg) argv[0] = static_cast<uint32_t>(strtoll(a.c_str(), nullptr, 10));
    bool ok = wasm_runtime_call_wasm(ctx->exec_env, func, has_arg ? 1 : 0, argv);
    ctx->finished = true;
    watchdog.join();

    if (ctx->timed_out) return env->NewStringUTF("__TIMEOUT__");
    if (!ok) {
        const char *ex = wasm_runtime_get_exception(ctx->instance);
        return env->NewStringUTF(ex ? ex : "__ERROR__call failed");
    }
    char out[64];
    snprintf(out, sizeof(out), "{\"ret\":%u}", argv[0]);
    return env->NewStringUTF(out);
}

JNIEXPORT void JNICALL
Java_com_pluginos_host_wasm_WamrBridge_nativeUnload(JNIEnv *env, jobject, jlong ptr) {
    auto *ctx = reinterpret_cast<InstanceCtx *>(ptr);
    if (!ctx) return;
    if (ctx->exec_env) wasm_runtime_destroy_exec_env(ctx->exec_env);
    if (ctx->instance) wasm_runtime_deinstantiate(ctx->instance);
    if (ctx->module) wasm_runtime_unload(ctx->module);
    if (ctx->bridge) env->DeleteGlobalRef(ctx->bridge);
    delete ctx;
}

} // extern "C"
