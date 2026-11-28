/* PluginOS 插件侧 WASM SDK（开发者文档 §2 plugin-sdk/wasm-sdk）
 *
 * 插件唯一的外部通道是宿主导入函数（env 模块）：
 *   host_emit_state(ptr, len)                    推送 STATE_SYNC payload
 *   host_call_capability(req, len, resp, cap)    能力调用（必须已声明并获授权）
 *
 * 信封（version/token/seq/payloadHash）由宿主通道自动补齐，
 * 插件只负责产出 payload JSON。禁止任何直接系统调用（无 WASI）。
 *
 * 导出约定：
 *   plugin_init()                 加载后初始化（可选）
 *   plugin_on_event(event_id:i32) 宿主 UI 事件（组件 id 的哈希）
 */
#ifndef PLUGIN_OS_SDK_H
#define PLUGIN_OS_SDK_H

#include <stdint.h>
#include <stdio.h>
#include <string.h>

__attribute__((import_module("env"), import_name("host_emit_state")))
extern void po_host_emit_state(int32_t ptr, int32_t len);

__attribute__((import_module("env"), import_name("host_call_capability")))
extern int32_t po_host_call_capability(int32_t req_ptr, int32_t req_len,
                                       int32_t resp_ptr, int32_t resp_cap);

/* 推送全量快照：tree_json 为 {"id":"root","target":"Column",...} */
static inline void po_emit_full(const char *tree_json) {
    char buf[4096];
    int n = snprintf(buf, sizeof(buf), "{\"mode\":\"full\",\"tree\":%s}", tree_json);
    if (n > 0) po_host_emit_state((int32_t)(intptr_t)buf, n);
}

/* 推送增量：ops_json 为 [{id,action,target,state},...] */
static inline void po_emit_diff(const char *ops_json) {
    char buf[4096];
    int n = snprintf(buf, sizeof(buf), "{\"mode\":\"diff\",\"ops\":%s}", ops_json);
    if (n > 0) po_host_emit_state((int32_t)(intptr_t)buf, n);
}

/* 能力调用：返回写入 resp 的字节数；<0 表示失败。
 * 例：po_call_capability("storage.local.write",
 *                        "{\"key\":\"count\",\"value\":\"1\"}", resp, sizeof(resp)); */
static inline int32_t po_call_capability(const char *capability, const char *args_json,
                                         char *resp, int32_t resp_cap) {
    char req[2048];
    int n = snprintf(req, sizeof(req), "{\"capability\":\"%s\",\"args\":%s}",
                     capability, args_json);
    if (n <= 0) return -1;
    return po_host_call_capability((int32_t)(intptr_t)req, n,
                                   (int32_t)(intptr_t)resp, resp_cap);
}

#endif /* PLUGIN_OS_SDK_H */
