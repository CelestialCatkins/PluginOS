;; PluginOS 示例插件（WAT 源码）
;; 编译：wat2wasm plugin.wat -o plugin.wasm   （wabt 工具集）
;; 打包：python3 ../tools/plugin-pack/pack_plugin.py .
;;
;; 行为：收到宿主 UI 事件后，经 host_emit_state 推送一条 diff，
;; 把 txt_status 更新为「已收到点击事件」。全程经 UDS → 权限网关。
(module
  (import "env" "host_emit_state" (func $emit (param i32 i32)))
  (memory (export "memory") 1)
  (data (i32.const 0) "{\"mode\":\"diff\",\"ops\":[{\"id\":\"txt_status\",\"action\":\"update\",\"target\":\"Text\",\"state\":{\"text\":\"已收到点击事件\"}}]}")
  (func (export "plugin_init"))
  (func (export "plugin_on_event") (param i32)
    i32.const 0
    i32.const 118
    call $emit)
)
