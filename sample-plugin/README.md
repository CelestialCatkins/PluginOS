# 示例插件构建步骤

1. 安装 wabt（提供 wat2wasm）：https://github.com/WebAssembly/wabt
2. 编译 wasm：`wat2wasm plugin.wat -o plugin.wasm`
3. 打包签名：`python3 ../tools/plugin-pack/pack_plugin.py . -o demo-plugin.zip`
4. 在 PluginOS「插件」页导入 demo-plugin.zip，拖入画板运行。

说明：
- 未启用 WAMR（Stub 运行时）时，初始 ui.json 正常渲染，点击事件不产生状态更新；
- 启用 WAMR（-Ppluginos.wamr=true）后，点击按钮会触发 plugin_on_event，
  插件经网关推送 diff，txt_status 变为「已收到点击事件」。
