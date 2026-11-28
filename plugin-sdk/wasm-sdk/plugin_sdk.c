/* 示例：最小可运行插件骨架。用 clang --target=wasm32 -nostdlib 编译，
 * 或直接参考 sample-plugin/plugin.wat。 */
#include "plugin_sdk.h"
#include <stdio.h>

static int click_count = 0;

__attribute__((export_name("plugin_init")))
void plugin_init(void) {
    po_emit_diff("[{\"id\":\"txt_status\",\"action\":\"update\",\"target\":\"Text\","
                 "\"state\":{\"text\":\"插件已初始化\"}}]");
}

__attribute__((export_name("plugin_on_event")))
void plugin_on_event(int32_t event_id) {
    (void)event_id;
    click_count++;
    char ops[512];
    snprintf(ops, sizeof(ops),
             "[{\"id\":\"txt_status\",\"action\":\"update\",\"target\":\"Text\","
             "\"state\":{\"text\":\"已点击 %d 次\"}}]", click_count);
    po_emit_diff(ops);
}
