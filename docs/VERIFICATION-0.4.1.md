# 拾日 0.4.1 验证记录

- 版本：`versionCode 5`，`versionName 0.4.1`。
- JVM 与静态检查：`:app:test :core:test :app:lintDebug` 通过。
- 构建：`:app:assembleDebug :app:assembleRelease :app:assembleDebugAndroidTest` 通过。
- Android Emulator API 35：`imeSendKeepsTheUserMessageVisibleImmediately` 通过；`logsScreenOpensWithoutLeavingTheApp` 通过。
- 手动 emulator 流程：无 API 配置时输入按 Enter 后，用户消息保留，随后出现“输入已保留，可重试”的失败结果；无 `FATAL EXCEPTION`。
- 完整设备套件：18 项中 12 项通过，6 项仍因既有备份数据版本断言和两个中文文本断言失败；这些失败未归因于本次聊天/日志修复。
- Release APK：使用现有个人签名，APK Signature Scheme v2 验证通过。
