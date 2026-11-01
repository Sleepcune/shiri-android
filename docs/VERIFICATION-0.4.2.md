# 拾日 0.4.2 验证记录

- 版本：`versionCode 6`，`versionName 0.4.2`。
- 回归测试：循环待办昨天已完成时，今天不会被归入“已过期”。
- JVM 与静态检查：`:app:test :core:test :app:lintDebug` 通过。
- 构建：`:app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest` 通过。
- API 诊断：运行日志会记录每个模型请求的输入字符数、模式、耗时、输出字符数和失败原因；不记录请求正文或 API Key。
- 说明：未使用旧的 API Key 进行真实请求；真实接口耗时需在用户已轮换密钥后，通过运行日志中的“开始/完成/耗时”记录确认。
