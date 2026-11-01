# Hubra 运行时问题修复计划

## Goal
修复两个已在 Android 运行时复现的问题：回车不能发送导致输入状态异常，以及点击“运行日志”因 Compose 滚动约束崩溃；完成设备级回归验证后再生成新 APK。

## 当前证据与假设
- 已用 Android Emulator API 35 安装 `deliverables/Shiri-0.4.0-debug.apk`。
- **日志页崩溃已确认**：logcat 报告 `Vertically scrollable component was measured with an infinity maximum height constraints`，点击日志后进程退出；不是 API 错误，也不是日志 JSON 反序列化。
- **回车问题已确认方向**：`ChatScreen.kt` 的 `OutlinedTextField` 未设置 `KeyboardOptions`/`KeyboardActions`，默认多行输入；按回车会插入换行，不会调用 `send`。
- 发送按钮路径会先清空输入，再异步调用 `ChatService.send`；修复回车后必须验证无 API 配置时用户消息仍保留并显示失败/待重试结果。
- 现有 JVM 单元测试和 APK 构建只能证明编译/纯逻辑，不足以证明 Compose 运行时；本轮必须执行 emulator + adb/Android instrumentation。

## 架构 / 处理方式
只修改承重路径，不重做 UI。让 Scaffold 内容容器明确占满可用高度，保证日志 `LazyColumn` 获得有限高度；让聊天输入框使用 IME Send 动作，并把回车动作复用同一个提交函数，保留多行输入能力但使用 `Ctrl/换行` 不作为默认发送路径（首版采用 IME Send）。

## 步骤

1. **建立当前运行时基线**
   - 命令：
     ```bash
     ./gradlew :app:test :core:test :app:lintDebug
     ```
   - 预期：当前基线测试通过；该结果不作为运行时修复证据。
   - 已完成：emulator 复现日志页崩溃，并保存关键 logcat 证据。

2. **修复日志页的有限高度约束**
   - 文件：`app/src/main/java/com/hubra/app/ui/HubraRoot.kt`
   - 将 Scaffold content 中的 `Box(Modifier.padding(padding))` 改为 `Box(Modifier.fillMaxSize().padding(padding))`。
   - 保持 `LogsScreen.kt` 使用单一 `LazyColumn`，不再添加第二个垂直滚动父容器。

3. **先增加回车发送的可测试提交函数**
   - 文件：`app/src/main/java/com/hubra/app/ui/ChatScreen.kt`
   - 在输入框前定义本地 `submit()`：读取 `text.trim()`，清空文本，并在有文本或附件时调用 `send(...)`。
   - 发送按钮的 `onClick` 和 `KeyboardActions(onSend=...)` 都只调用 `submit()`，避免两个路径行为不一致。
   - 配置 `KeyboardOptions(imeAction = ImeAction.Send)`；保留 `maxLines=5`，但 IME 回车执行发送。

4. **增加 Android 回归断言**
   - 文件：`app/src/androidTest/java/com/hubra/app/HubraUiTest.kt`
   - 保留按钮发送测试；增加使用 `performImeAction()` 的测试，断言输入文字仍出现在消息列表中。
   - 日志测试增加返回/进程未退出的后续断言。

5. **编译与静态验证**
   - 命令：
     ```bash
     ./gradlew :app:test :core:test :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest
     ```
   - 预期：所有任务成功，lint 无 error；若失败，先修复编译/测试问题再进入设备验证。

6. **设备级验证**
   - 安装新 debug APK 到 API 35 emulator。
   - 测试 A：打开设置 → 运行日志；预期不退出应用，页面出现“运行日志”。
   - 测试 B：进入聊天输入框，输入 `回车回归测试`，执行 IME Send；预期用户消息立即出现在消息列表；无 API 配置时应出现“输入已保留/可重试”类结果，而不是静默消失。
   - 命令：
     ```bash
     adb logcat -c
     adb install -r deliverables/Shiri-0.4.0-debug.apk
     adb shell am force-stop com.hubra.app
     adb shell monkey -p com.hubra.app 1
     adb logcat -d -v threadtime
     ```
   - 预期：无 `FATAL EXCEPTION`，前台应用仍为 `com.hubra.app/.MainActivity`。

7. **验收与版本**
   - 若设备验证通过，版本升为 `0.4.1`，重新构建 debug/release，更新 changelog/verification，并创建新 Git commit。
   - 若设备验证仍失败，不生成“已修复”结论；保留 logcat 堆栈，继续定位具体 Compose/状态路径。

## 测试 / 验收标准

- 日志页：冷启动、空日志、有日志、清除日志后重新打开均不崩溃。
- 回车发送：IME Send 调用发送回调；用户消息立即可见；网络/API失败时消息保留且有可见重试或失败状态。
- 发送按钮：行为与回车一致。
- logcat：复现流程中没有 `FATAL EXCEPTION`，应用进程不退出。
- JVM、lint、APK、AndroidTest 编译全部通过；设备验证单独记录，不能用编译结果替代。

## 风险、取舍与未决项

- 设备级 API 请求不使用真实密钥；验证发送链路时使用空配置/离线路径，避免再次泄露凭据。
- 如果目标输入法不报告 `ImeAction.Send`，需要额外检查 `singleLine`/`KeyboardOptions` 和输入法行为；不得仅凭 `performClick` 测试代替真实 IME 测试。
- 如果日志页修复后仍崩溃，下一步只根据新的完整堆栈定位，不再猜测 Snackbar 或 JSON 读取。
