# 素日 0.5.3 验证记录

## 当前发布物

- 应用 ID：`com.hubra.app`；`versionName=0.5.3`；`versionCode=11`；minSdk 26 / targetSdk 35。
- 正式安装包：`deliverables/Suri-0.5.3-release.apk`，不是 Debug APK。
- `aapt dump badging` 已读取包名/版本；`apksigner verify --verbose --print-certs` 通过 APK Signature Scheme v2。
- 签名证书 SHA-256 与本机保留的 0.5.2 Release 相同；校验和见 `deliverables/Suri-0.5.3-SHA256SUMS.txt`。
- 本次只在模拟器安装 Debug 变体进行界面/动作测试；未将 Release 安装到真实手机，也未把同签名核验冒充升级数据迁移验收。

## 最终自动化

```bash
./gradlew :core:test :app:testDebugUnitTest :app:testReleaseUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease --console=plain
```

最终命令成功。测试 XML 聚合：

| 范围 | 测试数 | 失败/错误/跳过 |
|---|---:|---:|
| core JVM | 93 | 0 / 0 / 0 |
| app Debug JVM | 125 | 0 / 0 / 0 |
| app Release JVM | 125 | 0 / 0 / 0 |

Debug / Release 是各自构建变体，不把重复测试累计成独立覆盖数。Lint 通过；仍有项目警告，不宣称无警告。

Android 35 / AOSP Launcher3、`emulator-5554`，最终针对以下四个测试类执行同一次 instrumentation，结果 `OK (4 tests)`：

1. `WidgetRenderingTest`：六类 × 三个尺寸 × 三个字体缩放，共 54 个真实 Android Glance 合成与 RemoteViews inflation 组合；检查正文非空、没有错误布局、文字行框不裁切。它不是启动器截图的替代。
2. `WidgetEssentialTextTest`：120×51dp、2 倍字体下，今/明计数及 NEXT 待补标记实际文本 layout 未被省略。
3. `WidgetBackgroundTest`：真实 Android Canvas 验证 65% / 100% 背景中心 alpha 和圆角透明像素；旧 SRC_ATOP 染白控制明确复现 166 被变为 255 的错误。
4. `WidgetCompactActionTest`：140×100dp 待办实际 RemoteViews 完成动作写回仓库；140×120dp 支出快速入口实际打开 `MainActivity`，回读 `page=chat, action=add`。使用显式模拟器合成数据，非个人记录。

未运行整个项目所有历史 Android 仪器测试；以上结果不等同于全项目设备套件通过。

## 实际启动器验收

六类 receiver 都由 `dumpsys appwidget` 确认绑定到 `com.android.launcher3`，并逐类采集 `LauncherAppWidgetHostView`、同帧 UI XML 与屏幕 PNG：

| 组件 | 实际核对 |
|---|---|
| 下一节课 | 日期、课程名、时间、教室、周次待补；缩小与大字体摘要 |
| 今明课程 | 两天分组、各自课程数、每一天至少一门的容量分配、隐藏条数、待补 |
| 本周课表 | 正常大尺寸七天；小尺寸按完整七天给出隐藏天数与整周入口 |
| 待办清单 | 长名称省略、时间保留、44dp 完成操作持久化、打开新增对话框 |
| 今日支出 | 账户、遮罩、取消遮罩后的数值、真实配置页深色/遮罩保存、快速记账 |
| 今日总览 | 课程/待办/支出层次、待办与快速输入分离入口、字体变大后的摘要 |

已查看：默认字体、组件深色、系统 2 倍字体、空数据，以及 945×1680 → 945×1400 的更小实际启动器视口。也通过启动器 XML 中的 resize handle 对六类执行/检查缩放，实际边界写入证据索引；其中今明课程同时检查更小视口的实际重新测量。

- 最终代表截图拼图：`deliverables/Suri-0.5.3-screens/FINAL-widgets-overview.png`。
- 缩小后的组件：`FINAL-widgets-dark.png`；大字体：`FINAL-widgets-font2.png`。
- `evidence-index.json` 保存每次采集的模式、具体宿主、边界、PNG/XML 文件名和原始可见文本。
- 所有截图中的课程/账户/待办均为明确的模拟器测试夹具，不作为真实用户记录；夹具命令保存原始状态并在验收后还原。
- `dark-*-final` 早期采集中曾发现 instrumentation 退出早于 Glance 异步更新，已重采 `*-verified` 和 `shipping-*`；早期图不作为最终通过依据。

## 独立审查与回归关闭

独立审查最初为 **未通过**，指出最小待办动作、紧凑记账动作、整周遗漏、旧 API 透明度和紧凑要点省略五项问题。已分别修复，并由父代理用 13 项 policy 测试、最终四个 Android 测试和真实启动器复查关闭；没有将此表述为审查者独立复审批准。

## 仍未覆盖

- API 26–30 启动器实际渲染与 65%/100% 壁纸透出未在旧 API 设备实测：当前 SDK 只有 Android 35 镜像。位图 alpha 路径已在 Android 35 的真实 Canvas 验证，但不是 Android 30 启动器证据。
- 未测试真实手机、OEM 字体/桌面、锁屏/电池策略、横屏全流程，未测试真实 API 服务。
- 未对每个界面入口、每种配色、每个自定义超长金额做穷举。不把截图、纯预算算术或成功编译扩写成这些结论。
