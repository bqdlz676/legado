任务号: Q-868
锚点卡：docs/锚点/Q-868-FtoB跨闸收口.md
线=功能 F（F→B 跨闸收口：消除 `BottomWebViewDialog` 持有前台许可期间经 `AnalyzeUrl` → `BackstageWebView` 进入后台闸的嵌套路径；不改公开签名 / ApiContract；新逻辑接好即删旧路径，不留兼容层）
改动文件: 改 `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`；新增 `app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`；本单报告与反思文件。
未验证项: 未本地编译、未跑 JVM 单测、未真机运行；类型推断 / 协程契约 / 组合期咬合只有云端 clean 编译 + `testAppDebugUnitTest` 全绿能判，本单不替 CI 背书；未 commit / push（开工基线 HEAD `78099c10`，生产件与本单 docs 仍在工作区，未暂存）。

## 守则回执

- 指纹（`python3 data_scripts/check-onboarding.py --emit` 实跑）：docs/机制-总控必读.md=7b2382791fda；docs/机制-子代理必读.md=50e36992be35；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43。
- 逐字引用 1：「**R57 一条缺陷一单**：只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:18）
- 逐字引用 3：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:24）
- 适用条款：R57 一条缺陷一单（只收口弹窗 F→B 嵌套，其余挂账进交接节）；禁 git 写操作（未 add/commit/push）；禁本地编译（未跑 gradle/javac/kotlinc/单测）；文件域独占（只碰弹窗与新增测试，他人在途文件未动）；grep 回证（每处改动贴真实输出）；改后先 grep 确认写入再报完成；新公开入口自证接线（本单无新生产公开符号，测试类为 JVM 契约测试）；Kotlin 语法预检必跑（kotlin-syntax-lint PASS）。

## 总结论

**有条件通过（编译 / 运行期真值待云端 CI）**：Q-858 验收判据 3 判 FAIL 的唯一命中路径——`BottomWebViewDialog` 在 `ForegroundWebViewGate` 许可持有期内，经 `AnalyzeUrl.getStrResponseAwait` → `BackstageWebView.getStrResponse` 进入 `BackstageScrapeGate`——已收口。采用方案 A 的子型「后台抓取全程不持前台许可」：前台许可不再于 bootstrap 期预占，推迟到辅助后台抓取返回、弹窗自有 WebView 进入展示阶段后再 acquire；抓取调用栈内不持有前台许可，两闸恢复「独立、不互相嵌套、不重复套层」口径。新增 JVM 静态契约测试锁定「抓取点在 acquire 之前、持有段内无后台闸入口标识」。静态面：kotlin-syntax-lint PASS（2 文件）、check-ext-imports PASS、check-orphan-entries 无新增孤儿。

## 一、任务与范围

已落地背景（任务书与验收复核给定，不重新论证）：

- 前台闸 `app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt:27`（`internal object`），私有 `Semaphore` 额度取自 `WebViewPool.CACHED_WEB_VIEW_MAX_NUM`；后台闸 `app/src/main/java/io/legado/app/help/http/BackstageScrapeGate.kt:24`，各自独立计数，F→B 单向、非循环死锁。
- 闸面自述边界：`app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt:25`「两闸不互相嵌套、不重复套层」。
- FAIL 命中链（验收 `docs/验收-复核-Q858-前台直取池额度闸.md` §三判据 3）：弹窗 `:809` 取前台许可 → 持有至 `onDestroyView` 才释放；同链 `:874` `analyzeUrl.getStrResponseAwait().body` → `app/src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt:497` / `:509` `BackstageWebView(...).getStrResponse()` → `app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:76` `BackstageScrapeGate.withScrapePermit {` 取后台许可。

本单文件域（只做这些）：

1. `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`——调整前台许可生命周期，消除嵌套。
2. `app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`——新增跨闸嵌套静态契约测试。

明确不做（越界即判废）：

- 不动 `ForegroundWebViewGate.kt` / `BackstageScrapeGate.kt` / `BackstageWebView.kt` / `AnalyzeUrl.kt` / `WebViewPool.kt` 的既有逻辑与公开签名。
- 不改额度常量、不引入第三道闸、不做跨宿主结构合并。
- 不动他人在途文件（`git status` 中其余 M/D/?? 条目均非本单产物）；不改台账 / 队列 / `data_scripts/*`。

## 二、问题路径与改前证据

改前调用链（工作区基线，HEAD `78099c10` 之上的未提交 Q-858 接线）：

- `BottomWebViewDialog.onViewCreated`：`lifecycleScope.launch` 内先 `ForegroundWebViewGate.acquire()`，`!isActive` 自归还，置 `foregroundPermitHeld = true`，再 `setupDialogWebView(view)`。
- `setupDialogWebView` 内 `launch(IO)`：解析 config / 取源后，`analyzeUrl.getStrResponseAwait().body` 走后台 WebView 抓取（后台闸在此 acquire）。
- 许可直到 `onDestroyView` 才配对归还。即：后台抓取段整段落在前台许可持有期内。

grep 穷举（改前现状，本单复跑）：

```
$ grep -n "ForegroundWebViewGate\|foregroundPermitHeld\|getStrResponseAwait" app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt
77:import io.legado.app.help.http.ForegroundWebViewGate
309:    private var foregroundPermitHeld = false
809:            ForegroundWebViewGate.acquire()
811:                ForegroundWebViewGate.release()
814:            foregroundPermitHeld = true
874:                val html = args.getString("html") ?: analyzeUrl.getStrResponseAwait().body
1032:        if (foregroundPermitHeld) {
1033:            ForegroundWebViewGate.release()
1034:            foregroundPermitHeld = false
```

其余五处前台宿主（BookInfoActivity / WebViewActivity / WebViewLoginFragment / ReadRssActivity / VideoPlayerActivity）对 `AnalyzeUrl` / `getStrResponse` / `BackstageWebView` 零直接命中（本单复跑结果见 §五）。

## 三、收口方案选择（A / B 论证）

任务书给定两个方向：

- **A) 后台抓取段不跨调用持前台许可**（先释放前台许可再进后台闸，或后台抓取全程不持前台许可）。
- **B) 弹窗内二次取池改走已持有实例复用**，不再 acquire 后台闸。

### 选型：A（子型：后台抓取全程不持前台许可）

理由：

1. **语义对齐闸面自述**。`ForegroundWebViewGate.kt:24-25` 自述「本闸只罩前台可见 WebView 屏幕；后台 JS 抓取仍走 `BackstageScrapeGate`，两闸不互相嵌套」。弹窗在 bootstrap 期取到的只是空容器，辅助后台抓取返回之前自有 WebView 尚未进入展示阶段；此阶段本不该占前台在飞额度。把许可推迟到展示阶段开始，与闸的职责口径一致。
2. **状态机最简，规避归还/重获竞态**。若选「先释放再重获」的 A1 子型，许可在抓取窗口内翻转两次（持→释→持），抓取期间弹窗被销毁时，重获必须加 `isActive / isRemoving` 守卫，漏一处即许可泄漏；A2 子型（本单采用）全程一次 acquire、一次配对 release，取消路径沿用既有 `!isActive` 自归还模式，与其余五处宿主的配对形态一致。
3. **B 的改动面与风险在无编译链下不可控**。B 要求后台抓取复用弹窗已持有的前台实例：`BackstageWebView` 内部持有自己的实例生命周期（`load` / JS 注入 `nameSource`/`nameJava`/`nameCache` / 重定向嗅探 / 重试间隔 / `destroy`），搬到弹窗实例要么改 `AnalyzeUrl` / `BackstageWebView` 接入签名（违反「不改公开签名」约束），要么在弹窗复制一套客户端逻辑；且复用前台实例做抓取会污染待展示页面的历史、JS 上下文与 cookie，现架构两台实例隔离是有意为之。无本地编译链下做此重构，二阶风险过高。
4. **隔离算术不变**。两闸仍各自独立 `Semaphore`，前台满档不吃后台额度、后台满档不吃前台额度；本单只移动前台许可的起算时点，不动额度来源与配对口径。

### 反例自检（先假设本方案错误）

- **反例 1：bootstrap 窗口前台软顶失效。** 推迟 acquire 后，抓取慢的弹窗在拿到展示许可前已持有一个物理池实例；极端并发下多个慢抓取弹窗各占一实例、前台闸软顶在 bootstrap 窗口未生效。评估：池侧 `WebViewPool.acquire` 本就按需新建、从不拒绝（验收 §四已述），闸是软顶不是硬顶；该窗口只覆盖单次后台抓取（既有 60s `withTimeout` 预算兜底），不覆盖整屏展示。可接受，登记为边界（§八）。
- **反例 2：抓取失败的错误展示页不占前台额度。** 失败通路 `onFailure` 直接渲染错误页，未 acquire 前台许可。评估：错误页是瞬态兜底展示，不进入后台闸；不违反「持前台许可期间不进后台闸」的收口目标。若后续要求错误页也占展示额度，需在 `onFailure` 前补 acquire，属增强项非本单缺陷。
- **反例 3：许可推迟后与物理实例生命周期脱钩。** 物理实例 `:814` 取池、许可 `:874` 起算，两者不再同生同灭。评估：实例归还口 `onDestroyView:1030` 不变；许可标记 `foregroundPermitHeld` 独立守卫，未 acquire 时 teardown 不误还。脱钩只发生在 bootstrap 窗口，teardown 配对仍闭环。

## 四、改动点（文件 :: 符号 + 行 + before/after）

### 4.1 `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`

**改动 1：`onViewCreated`（`:806-811`）——移除 bootstrap 期预占许可。**

before：

```kotlin
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    viewLifecycleOwner.lifecycleScope.launch {
        // Q-858：前台取池先过独立在飞闸；许可不足 FIFO 排队，不静默丢弃。
        ForegroundWebViewGate.acquire()
        if (!isActive) {
            ForegroundWebViewGate.release()
            return@launch
        }
        foregroundPermitHeld = true
        setupDialogWebView(view)
    }
}
```

after：

```kotlin
override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)
    // Q-868：前台许可不在 bootstrap 期预占；辅助后台抓取返回、进入展示阶段后再 acquire。
    // 后台抓取调用栈内不持有前台许可，收口 F→B 跨闸嵌套（两闸独立、不互相嵌套、不重复套层）。
    setupDialogWebView(view)
}
```

**改动 2：`setupDialogWebView` 内 IO 协程（`:872-879`）——抓取返回后再取前台许可。**

before（`html` 非空校验后直接进入拼接 / 展示）：

```kotlin
if (html.isNullOrEmpty()) {
    throw NoStackTraceException("html is NullOrEmpty")
}
preloadJs = args.getString("preloadJs")
```

after：

```kotlin
if (html.isNullOrEmpty()) {
    throw NoStackTraceException("html is NullOrEmpty")
}
// Q-868：后台抓取已返回，此刻才取前台在飞许可；许可持有期从展示阶段开始，
// 不跨越上面的后台抓取调用栈——持前台许可期间不再进后台闸。
ForegroundWebViewGate.acquire()
if (!isActive) {
    ForegroundWebViewGate.release()
    return@launch
}
foregroundPermitHeld = true
preloadJs = args.getString("preloadJs")
```

**改动 3：字段注释（`:308-310`）——许可生命周期口径更正。**

before：`// Q-858：前台在飞闸许可持有标记；与池实例同生同灭，onDestroyView 配对归还。`

after：

```kotlin
// Q-858/Q-868：前台在飞闸许可持有标记；展示阶段 acquire、onDestroyView 配对归还，
// 持有期不覆盖辅助后台抓取段（Q-868 收口跨闸嵌套）。
private var foregroundPermitHeld = false
```

**未改动**：`onDestroyView` 归还口（`:1029-1036`）配对逻辑保持原样——`foregroundPermitHeld` 守卫下 `release()` 并复位标记；池实例归还 `:1030` 不变。取消路径沿用既有模式：`acquire` 后 `!isActive` 自归还并 `return@launch`，不置标记。

### 4.2 新增 `app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`（100 行）

- `dialog scrape returns before foreground permit and held region has no backstage entry`：读弹窗源码，断言抓取点行号 < acquire 行号；acquire 到最后一次 release 的持有段内不含 `BackstageWebView(` / `getStrResponseAwait(`；acquire 计数 1、release 计数 2（取消路径自归还 + teardown 配对归还）。
- `other foreground hosts do not reference backstage scrape entry`：对其余五处前台宿主源码做只读扫描，断言不含后台闸入口标识。
- 正向计数防空转：两条用例先断言源文件确实包含前台闸引用与后台抓取引用，避免删空后断言空转（W5 负向自测自带正向计数）。

## 五、grep 回证（真实输出）

```
$ grep -n "ForegroundWebViewGate\|foregroundPermitHeld\|getStrResponseAwait\|setupDialogWebView" app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt
77:import io.legado.app.help.http.ForegroundWebViewGate
308:    // Q-858/Q-868：前台在飞闸许可持有标记；展示阶段 acquire、onDestroyView 配对归还，
310:    private var foregroundPermitHeld = false
806:    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
810:        setupDialogWebView(view)
813:    private fun setupDialogWebView(view: View) {
868:                val html = args.getString("html") ?: analyzeUrl.getStrResponseAwait().body
874:                ForegroundWebViewGate.acquire()
876:                    ForegroundWebViewGate.release()
879:                foregroundPermitHeld = true
1034:        if (foregroundPermitHeld) {
1035:            ForegroundWebViewGate.release()
1036:            foregroundPermitHeld = false
```

次序回证（脚本模拟契约断言，0 基行号）：`scrape 867 < acquire 873`；持有段（873..1034）内 `BackstageWebView(` = False、`getStrResponseAwait(` = False；acquire 计数 1、release 计数 2。

其余五处前台宿主后台入口扫描：

```
$ grep -nE "AnalyzeUrl|getStrResponseAwait|BackstageWebView" \
    app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt \
    app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt \
    app/src/main/java/io/legado/app/ui/login/WebViewLoginFragment.kt \
    app/src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt \
    app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt
（零命中）
```

机检实跑：

```
$ python3 data_scripts/kotlin-syntax-lint.py <弹窗.kt> <CrossGateNestingContractTest.kt>
KOTLIN-LINT: PASS（2 个文件）

$ python3 data_scripts/check-ext-imports.py <弹窗.kt>
✓ 扩展函数 import 齐全

$ python3 data_scripts/check-orphan-entries.py --list
扫描声明 19 个；无外部引用 0 个：
```

## 六、锁定断言 / 单测说明

**为何是静态契约测试而非 fake Semaphore 行为断言**：两闸许可在合法并发下本就可被不同协程同时持有，全局计数无法区分「同一调用栈嵌套」与「合法并发占用」；嵌套是调用点次序属性，JVM 单测面拿不到 Android Fragment 的调用栈。仓内既有同类结构锁定先例：`app/src/test/java/io/legado/app/base/BackgroundImageThreadingTest.kt:11` 即读源码断言 `Dispatchers.IO` / `isFinishing` 结构事实。本测试沿用同一模式（双源码根 `src/main/java` / `app/src/main/java` 兜底，与 `BundlePayloadContractTest.kt:80` 一致）。

**改坏推演（断言打中目标的能力）**：

- 若把 acquire 移回抓取调用之前（回到 Q-858 FAIL 形态），`scrapeIndex < acquireIndex` 断言立即红。
- 若在持有段内新增任何 `BackstageWebView(` / `getStrResponseAwait(` 调用，持有段扫描断言立即红。
- 若 acquire / release 配对被改乱（漏归还、多归还），计数断言（1 / 2）或 teardown 守卫结构会偏离；计数本身不替代运行期泄漏验证，异常链可达性仍待 CI / 真机（§十一）。
- 若其余五处宿主未来新增后台抓取入口，第二条用例立即红。

测试函数名反引号内无 `/` 等 JVM 非法字符；无网络、无 Android View、无语料数据依赖，合成源码断言。

## 七、二阶三阶影响

- **直接效果**：弹窗后台抓取期间不再双占前后台额度；抓取调用栈进入 `BackstageScrapeGate` 时不持有 `ForegroundWebViewGate` 许可。
- **连带影响（点名受影响面）**：
  - `BottomWebViewDialog` 自身：前台许可起算时点后移；`onViewCreated` 不再经 `lifecycleScope.launch` 包裹即调 `setupDialogWebView`（该方法非 suspend，内部自有 `launch(IO)`，主线程调用与原 launch 内调用等价）。
  - `AnalyzeUrl` / `BackstageWebView` / 两闸：零改动，签名、额度、超时预算、配对 finally 口径不变。
  - 其余五处前台宿主：未改；其与后台闸无直接调用关系，本单测试把该事实锁成回归断言。
- **用户行为后果**：慢源抓取阶段弹窗仍按既有流程先加载后渲染；满档排队行为只发生在展示阶段 acquire 处，排队计入生命周期取消兜底，不新增空白态。
- **系统复杂度 / 维护成本**：未新增抽象层；仅一处许可起算时点后移 + 一条注释口径更正。接手者需知道「弹窗许可从展示阶段起算，不罩 bootstrap 抓取段」，注释已写在字段与 acquire 处。
- **三阶推演**：未来若弹窗新增第二处后台抓取（如展示期 JS 桥触发二次取池），必须落在已 acquire 的展示段之外，或按 §十交接项单独收口；结构测试会提示持有段内出现后台入口标识。

## 八、边界与反例兜底

1. **空数据 / html 直传**：`args.getString("html")` 非空时跳过 `getStrResponseAwait`，不进后台闸；许可仍在非空校验后 acquire，展示段配对不变。
2. **断网 / 源站超时**：后台抓取既有 60s `withTimeout` 与 `onFailure` 错误页通路兜底；失败路径不 acquire 前台许可，teardown 标记为 false，不误还。
3. **抓取期间销毁弹窗**：协程取消传播，`getStrResponseAwait` 抛 `CancellationException` 走 `onFailure`（原样重抛）；未走到 acquire，`foregroundPermitHeld` 保持 false，`onDestroyView` 只还池实例。
4. **acquire 排队期被取消**：沿用既有 `!isActive` 自归还模式；`acquire` 本身被取消时未持许可，不进 try、不多还一次（与 `withForegroundPermit` 注释口径一致）。
5. **缺字段 / 源为 null**：`:859-864` 既有 `it == null` 分支 toast + dismiss + `return@launch`，不走到 acquire；路径未变。

## 九、认知成本

- 本单未新增概念 / 新抽象；唯一口径变化是「弹窗前台许可从展示阶段起算」。字段注释与 acquire 处注释均写明适用条件，后续接手者无需翻历史轨迹即可理解。
- 测试类 `CrossGateNestingContractTest` 归在 `help/http` 包下，与两闸测试同目录；它断言的是弹窗结构事实，命名已含 Contract，不与闸语义单测混淆。

## 十、新发现问题（交接，本单未改）

1. **展示期 JS 桥间接链路未穷尽**：弹窗展示的自有 WebView 注入了 `WebJsExtensions` 桥（`BottomWebViewDialog.kt:268` 实现 `WebJsExtensions.Callback`），展示期页面 JS 经桥可能触发 `JsExtensions.kt:296/:329/:364` 或 `AnalyzeRule.kt:187` 的 `BackstageWebView`——若如此，属持有前台许可期间再进后台闸的间接路径。本单静态未追到桥内调用链，建议派单沿 `WebJsExtensions` → `JsExtensions` / `AnalyzeRule` 链路复核；状态：**待裁**。
2. **六处裸 acquire/release 无 finally 兜底**（Q-858 验收 §九.2 已入队）：本单弹窗仍走裸配对，异常链下 teardown 口是否必达依赖生命周期；未在本单扩大范围改走 `withForegroundPermit`；状态：**已入队（沿用 Q-858 挂账）**。
3. **两闸 `Semaphore(permits)` 未显式传 `fair = true`**（Q-858 验收 §九.3 已入队）：依赖 kotlinx-coroutines 默认值；状态：**已入队（沿用 Q-858 挂账）**。
4. **bootstrap 窗口前台软顶未覆盖**：推迟 acquire 后，慢抓取弹窗在展示许可起算前已持物理实例；是否需要在取池前预占逻辑闸，待主控裁决；状态：**待裁**。

## 十一、未验证项

- 未本地编译、未跑 JVM 单测、未真机运行；类型推断、重载解析、协程取消契约、源码根路径在 CI 工作目录下的解析，只有云端 clean 编译 + `testAppDebugUnitTest` 全绿能判。
- 测试读源码的相对路径（`src/main/java` / `app/src/main/java` 双根兜底）在 CI 单测工作目录下是否命中，待 CI 首跑确认；仓内既有同模式测试已在跑，风险低。
- 裸配对在异常链 / 早期生命周期回调下的许可可达性，静态推演不能证伪；满档排队首帧时序待真机复核。
- 展示期 JS 桥间接进后台闸链路（§十.1）本单未穷尽。

## 锚点卡

- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:806`——`onViewCreated`，移除 bootstrap 期前台许可预占。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:868`——后台抓取调用点 `getStrResponseAwait()`，位于前台 acquire 之前。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:874`——前台许可 acquire 起算点（展示阶段开始）。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:1034`——`onDestroyView` 配对归还口，标记守卫。
- `app/src/main/java/io/legado/app/help/http/CrossGateNestingContractTest.kt:75`——持有段无后台闸入口标识的结构断言。
- `app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:76`——后台闸接入点（本单未改，对照锚点）。
