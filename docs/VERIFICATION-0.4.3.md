# 拾日 0.4.3 验证记录

## 自动化
| 项目 | 结果 |
|---|---|
| `:app:testDebugUnitTest` | 96 / 96 通过（新增 7 项：思考程度归一化、旧配置兼容、400 拒绝识别、/models 地址、模型 ID 解析、MockWebServer 拉取与 Bearer 头、HTTP 401 报错） |
| `:app:testReleaseUnitTest` | 96 / 96 通过（首次运行因 emulator 占内存导致测试 JVM `mmap` 失败，单独重跑通过） |
| `:core:test` | 92 / 92 通过 |
| `:app:lintDebug` | 0 error |
| `assembleDebug / assembleRelease / assembleDebugAndroidTest` | 通过 |
| 设备 `connectedDebugAndroidTest`（AVD hubra-api-debug，API 35） | 21 项中 15 通过、6 失败 |

设备新增 `EditorDialogTest` 3 项全部通过：获取模型 → 选择填入主模型；备用模型追加且不重复；获取失败时错误显示在对话框内。

6 项失败与 0.4.1 基线一致，非本次引入：
- 4 项备份测试：`备份版本不支持`
- 2 项旧 UI 文字断言（`fourPagesAreUsable…`、`systemBackFromNestedSettings…`）。其中 `fourPagesAreUsable…` 已用 0.4.1 的 APK 在同一 emulator 上重跑，同样失败。

## 手动（emulator，adb + uiautomator + 截图）
- 安装后 `versionCode=7`、`versionName=0.4.3`。
- 启动器图标：朱红“日”字印章可辨认，无裁切。
- 聊天：回车发送后用户消息保留，无 API 时显示“输入已保留，可重试”；底部导航为暖色，不再偏紫；全程无 `FATAL EXCEPTION`。
- API 配置对话框：出现“获取模型列表”；思考程度下拉 5 档可选并回显；未填密钥时点击获取显示“请先填写 API Key”。

## 未验证
- 未用真实密钥联网测试（旧密钥已暴露，不再使用；emulator 无外网）。实际提速、对方代理是否透传 `reasoning_effort`、`/models` 是否开放，需要在手机上用新密钥确认，结果会出现在运行日志。
