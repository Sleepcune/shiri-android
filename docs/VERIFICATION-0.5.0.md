# 素日 0.5.0 验证记录

## 自动化
| 项目 | 结果 |
|---|---|
| `:core:test` | 93 / 93 通过（新增：palette 默认 ink、接受 celadon、拒绝未知值） |
| `:app:testDebugUnitTest` / `:app:testReleaseUnitTest` | 各 100 / 100 通过（新增 4 项：三套配色浅/深都不回退 Material 默认紫；配色互不相同且未知 id 回退水墨；水墨各色 RGB 差 ≤ 0x10；组件颜色跟随配色） |
| `:app:lintDebug` | 0 error，68 warning（与 0.4.3 持平；图标长路径已用 `tools:ignore="VectorPath"` 注明原因） |
| assemble debug / release / androidTest | 通过 |
| 设备 `connectedDebugAndroidTest`（AVD API 35） | 21 项中 15 通过、6 失败，失败项与 0.4.3 / 0.4.1 基线完全相同（4 项“备份版本不支持”，2 项旧 UI 文字断言） |

## 手动（emulator 截图 + uiautomator）
- 安装后 `versionName=0.5.0`，启动器名称为“素日”，图标完整、未被遮罩裁切。
- 设置 → 外观：依次切换 青瓷 / 朱砂 / 水墨 与 深色 / 浅色，均即时生效，无 `FATAL EXCEPTION`。
- 五组截图（水墨浅/深、朱砂浅、青瓷浅/深）：背景连续一色，无紫色残留；像素取样确认水墨浅色的内容区、应用底栏、系统导航条均为 `#F3F2EF`。
- 标题字放大检查为宋体类衬线（系统 Noto Serif CJK）。
- 回车发送：用户消息保留、气泡按内容宽度显示，无 API 时显示可重试提示。

## 已知限制
- 衬线标题依赖系统自带 CJK 衬线字体；个别厂商系统替换了字体时可能显示为黑体（不影响功能）。
- 未联网测试 API（无新密钥，emulator 无外网）。
