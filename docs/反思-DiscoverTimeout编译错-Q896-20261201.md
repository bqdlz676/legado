# 反思 · DiscoverTimeout 测试编译错（Q-896，2026-12-01）

1. **做了什么**：基线 HEAD `2e9c1e4f`，只改 `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt`：把 internal 构造的 `TimeoutCancellationException("...")` 直抛，换成私有夹具 `realTimeoutException()`，由 `runBlocking { withTimeout(1L) { delay(50) } }` 捕获真实超时实例再抛出；19 增 1 删。

2. **踩的坑 / 教训**：
   - 先查仓内先例再定方案：`JsSourceConfigTest.kt:476-481` 已用 `runBlocking + withTimeout` 接住 TCE，证明测试 classpath 有 coroutines、且 runBlocking 不解包 TCE；不必赌次选 SocketTimeoutException。
   - 构造函数 internal ≠ 类型不可见：类本身公开，`catch (t: TimeoutCancellationException)` 与返回类型标注都合法，只有 `new` 构造被禁。

3. **我可能判断错的地方**：
   - 未编译未跑测，`runBlocking` 在本测试 JVM 上是否被某条既有规则禁用（如禁协程调度器的夹具）尚未被 CI 证实；若 CI 复验报 classpath/调度器问题，回退次选抛公开 `SocketTimeoutException`（生产 285-286 等价识别）。
   - 真实 TCE 的默认文案与原桩 `"hero source timed out"` 不同；本用例不断言该分支文案，但若后续有人补 errorMessage 断言，需改用可携带文案的公开异常。

4. **遗留未决项**：云端 CI 编译与单测结果待回填；工作区另三个被其他线改动的测试文件未读未碰。

5. **给下任的一句话提醒**：回仓库复核 `DiscoverViewModel.kt:285-286` 是否仍是两类并列识别；若生产判据已收紧，本夹具的 TCE 覆盖要同步改判，不要照抄本反思结论。
