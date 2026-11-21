# 素日 0.5.2 验证记录

## 自动化
- `:core:test`：93 项通过，0 失败。
- `:app:testDebugUnitTest` / `:app:testReleaseUnitTest`：各 119 项通过，0 失败。
- `:app:assembleRelease`：成功；签名与 APK 元数据在重新构建后核验。

## 模拟器
- Android 35 AVD 上运行应用内“今日总览”，检查今天和明天的课表分组、课程顺序、教室/节次与周次待补提示。
- 截图：`deliverables/Suri-0.5.2-screens/today-and-tomorrow.png`。
- 说明：这是应用内总览截图，不是启动器桌面小组件截图；桌面小组件的启动器实际渲染和大字体验证仍未覆盖。

## 发布包
- 应用 ID：`com.hubra.app`；`versionName=0.5.2`，`versionCode=10`。
- Release APK 由本地 personal release key 签名，`apksigner verify` 通过（APK Signature Scheme v2）。
- Release APK：`deliverables/Suri-0.5.2-release.apk`；SHA-256 记录在同目录 `Suri-0.5.2-SHA256SUMS.txt`。
- 此 APK 已构建并验签，未安装到真实手机；模拟器上的界面检查使用 Debug 变体。
