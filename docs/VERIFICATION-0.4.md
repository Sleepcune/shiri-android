# 拾日 0.4.0 验证记录

- 版本：versionCode 4，versionName 0.4.0。
- JVM：`:core:test` 与 `:app:test` 应通过。
- 静态检查：`:app:lintDebug` 应通过。
- 发布构建：`:app:assembleDebug`、`:app:assembleRelease`、`:app:assembleDebugAndroidTest` 应通过。
- 设备回归：日志页打开不退出应用；输入文字后用户消息立即出现在对话列表；复制功能仅在对话菜单中出现。
- API 诊断：OpenAI-compatible endpoint 的普通请求和工具调用应分别返回 HTTP 200；慢响应不应在 10 秒默认读取超时处失败。
- 发布前检查：不要把 API Key、`local.properties`、`signing.properties`、`.jks` 或数据库加入 Git。
