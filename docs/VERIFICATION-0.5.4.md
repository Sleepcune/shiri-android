# 素日 0.5.4 验证记录

## 构建与版本
- 正式包：`deliverables/Suri-0.5.4-release.apk`，版本 `0.5.4 / 12`，应用 ID `com.hubra.app`。
- `aapt dump badging` 已核验包名/版本；`apksigner verify --verbose --print-certs` 通过 v2 签名，与 0.5.3 Release 的证书摘要相同。
- 校验和：`deliverables/Suri-0.5.4-SHA256SUMS.txt`。
- 界面检查安装的是最终源码的 Debug 变体；Release 单独构建、验签。没有把 Debug APK 当作正式安装包。

最终命令：
```bash
./gradlew :core:test :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease --console=plain
```
通过。测试 XML 聚合：core 93，app Debug 126，app Release 126；各范围失败、错误、跳过均为 0。Debug/Release 是两个构建变体，不把重复用例累计为不同覆盖。Lint 通过，项目仍有警告。

## Android 35 设备回归
最终一次定向仪器测试为 `OK (7 tests)`，不代表项目全部历史 Android 套件：
- `WidgetAppStyleTest` 三项：组件不重复出现支出标题，常规标题约定；125×176dp/2倍字体的窄标题与星期列不省略；新默认110×90dp和最小110×70dp下的待补/起始时钟、记账入口回归。
- `WidgetRenderingTest`：六类 × 五种尺寸 × 三种字体缩放，共 90 组合真实 Glance 合成/RemoteViews inflation 和文字高度检查。
- `WidgetEssentialTextTest`：120×51dp/2倍字体的今/明计数、待补标记不省略。
- `WidgetBackgroundTest`：真实 Canvas 中透明度与圆角透明像素。
- `WidgetCompactActionTest`：最小待办实际完成写回仓库；紧凑支出实际启动 `page=chat/action=add`。

红绿过程包含：旧版重复支出标题先失败；主课程/任务字级回归先失败；新版2倍字体窄标题曾被实际截图发现省略，补测试失败后改短标题与固定星期列。

## 实际视觉检查
模拟器 `emulator-5554`，Android 35 / AOSP Launcher3。六类均已实挂并保存同帧 XML/PNG：下一节课、今明课程、本周课表、待办清单、今日支出、素日总览。

- 软件原界面：`deliverables/Suri-0.5.4-screens/app-reference-chat.png`、`app-reference-today.png`、`app-reference-timetable.png`。
- 最新并排对照：`FINAL-app-and-widgets.png`，左为应用，右为真实启动器裁切，不是 HTML 概念稿。
- 浅色：`FINAL-paper-widgets.png`；深色：`FINAL-ink-widgets.png`；修正后的2倍字体：`FINAL-font2-widgets.png`。
- `evidence-index.json` 按模式与具体组件记录真实宿主边界和截图/XML文件。拼图中部分预览按格子放大；应用对照图按统一源像素比例排版。
- 初次 `FINAL-font2` 截图揭示的窄标题省略已修复；最终源码浅色/深色/大字模式为 `SHIPPING-paper` / `SHIPPING-ink` / `SHIPPING-font2`，不把较早图当作通过证据。
- 数据均为显式模拟器夹具，验收后还原并读取 Room payload 校验原始字段相同（revision 按设计增加）；系统字体恢复为 1.0，保留原始 945×1680 测试视口。

## 独立审查及补测
独立代码审查结果通过，无安全/逻辑阻断。审查建议补充新默认尺寸并让NEXT高度断言使用featureLineHeight，均已落实；补测发现110×70dp/2倍字下的待补与时钟半列过窄，补红测试后改为受限高度内上下分行，再执行最终全量JVM及七项设备测试通过。最后这个窄尺寸修订由父代理验证，不宣称审查者对之后修订独立复审。

## 验证边界
- 独立视觉意见仅认可设计方向，未据此宣称用户已经满意。
- 未测试真机/OEM桌面、API26–30启动器、Release覆盖升级后的个人数据迁移、横屏全部流程。
- 较早版本的已放置组件不会被强制缩小；2×2是新添加时的默认建议。透明度/遮罩等已有用户设置不被迁移重置。
- 小尺寸允许次要课程名、房间名省略或隐藏；保留计数、待补与可操作路径，不声称所有文字都在极小组件中完整显示。
