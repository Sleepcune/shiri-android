# 0.4.3：思考程度、在线获取模型、图标与风格

## 已确认的慢因（一级证据）
DeepSeek 官方 Chat Completions 文档：省略 `thinking` 且未提供 `reasoning_effort` 时，**默认开启思考模式，强度 high**，思考模式 max_tokens 默认 64K。
拾日当前请求体两者都不发送 → 每次对话都走 high 思考。

## 切片（每片先写失败测试）
1. ApiProtocol
   - `reasoningEffort(value)`：只允许 none/low/medium/high，其余（含空）→ null（不发送，跟随服务端默认）。
   - `modelsEndpoint(base)`：HTTPS 校验同 endpoint，去掉 `/chat/completions` 后拼 `/models`。
   - `parseModelIds(body)`：解析 OpenAI `{"data":[{"id":..}]}`，去重排序；空或格式错误给出中文错误。
2. ApiProfile 新增 `reasoningEffort: String = ""`（旧数据反序列化默认空 = 行为不变）。
3. ApiClient：有值时发送 `reasoning_effort`；若 HTTP 400 且错误提到 reasoning，记录日志并去掉该字段重试一次。
   日志“开始”行加 `思考=...`。新增 `listModels(baseUrl,key)`（GET /models，Bearer，20s）。
4. 编辑器：`Editor.fetchOptions`（可选）+ `Input.suggest`；对话框出现“获取模型列表”按钮，结果以下拉选择填入（备用模型为追加）。
   API 配置编辑器加“思考程度”下拉。
5. 图标：替换紫色日光卡片为朱红“日”字印章（前景/单色/背景同步）；主题由通用紫色改为暖色纸感 + 朱红主色；聊天气泡与输入框微调。
6. 验证：JVM 测试、lint、assemble；emulator 安装后截图检查启动器图标与聊天/设置页；设备测试覆盖“获取模型列表 → 选择 → 填入”。
7. 版本 0.4.3（versionCode 7），CHANGELOG/VERIFICATION，提交，交付 APK。

## 不做 / 未验证
- 不使用已暴露的旧 Key 做真实测速；实际提速需用户在 0.4.3 将思考程度设为“关闭”或“低”后查看运行日志耗时。
- 用户的端点是第三方代理，是否透传 `reasoning_effort` 未知；不支持时会自动去掉重试，日志里可见。
