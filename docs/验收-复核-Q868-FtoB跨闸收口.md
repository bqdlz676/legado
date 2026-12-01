# 验收复核 · Q-868 F→B 跨闸收口

> 机器头：被验 commit＝工作区快照（基线 HEAD `78099c10`，未暂存未推送，以工作区当前内容为准）；总结论＝**有条件通过（编译 / 运行期真值待云端 CI）**；判据 5 条：静态直接链路 4 条成立、1 条（判据 2 端到端）留间接开口；新缺陷数＝0（挂账沿用 Q-858 / 本单 §十）。
> 验收身份：独立验收代理，只读；未改任何生产 / 测试文件、未 git、未跑 gradle/javac/kotlinc、未裸 sleep。

## 守则回执

- 指纹：docs/机制-总控必读.md=51c8e0a5b618；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3
- 逐字引用 1：「**不复用写码代理**：如果发现写码方与验收方是同一上下文/同一代理，直接判定本次验收无效。」（docs/机制-验收代理必读.md:12）
- 逐字引用 2：「自己算行数、字节、`sha256`、`mtime`；自己写脚本比对（例：逐块逐字节比对原文与重排产物）。」（docs/机制-验收代理必读.md:26）
- 逐字引用 3：「**每条销项须给证据**：`文件:行` 或 grep 真实命中（命令 + 输出）；无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 适用条款：独立性（不采信写码方销项表，计数 / 行号自己重算）；逐字对照判据 5 条；自己取数（独立脚本复算 acquire/release/scrape 行号与持有段扫描）；§9 编译面硬规（新增测试文件 + import 改动，结论封顶「有条件通过（编译面待 CI）」）；§10 证据包原样贴入；未验证项显式披露，不替 CI / 真机背书。

## 一、被验对象与参照

- 方案声明：`docs/修复-Q-868-FtoB跨闸收口.md`（方案 A 子型 A2：后台抓取全程不持前台许可，许可推迟到展示阶段 acquire）。
- 生产件：`app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`。
- 契约测试：`app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`（本轮新增，100 行）。
- 参照闸面：`help/http/ForegroundWebViewGate.kt`、`help/http/BackstageScrapeGate.kt`、`help/http/BackstageWebView.kt`、`model/analyzeRule/AnalyzeUrl.kt`、`help/webView/WebViewPool.kt`。

## 二、逐条销项（证据为独立复算，非写码方自评）

### 判据 1）收口成立性：后台抓取调用栈内不持前台许可 —— 静态成立（PASS-静态）

- 抓取点：`BottomWebViewDialog.kt:868` `val html = args.getString("html") ?: analyzeUrl.getStrResponseAwait().body`。
- 前台 acquire 点：`BottomWebViewDialog.kt:874` `ForegroundWebViewGate.acquire()`。
- 次序：独立脚本复算（0 基 / 1 基）：`scrapeIndex=867 (1-based 868) < acquireIndex=873 (1-based 874)`，即抓取调用点在 acquire 之前；抓取返回（含进入 `AnalyzeUrl.kt:497` / `:509` `BackstageWebView(...).getStrResponse()` → `BackstageWebView.kt:76` `BackstageScrapeGate.withScrapePermit {` 的整段）发生在前台许可尚未取得的窗口内。
- `onViewCreated` 已移除 bootstrap 预占：`BottomWebViewDialog.kt:806-811` 仅 `super.onViewCreated(...)` 后直调 `setupDialogWebView(view)`，函数体无 `ForegroundWebViewGate.acquire()`。
- 实跑输出（独立脚本，非仓内测试）：
  ```
  acquire(0-based): [873] 1-based: [874]
  release(0-based): [875, 1034] 1-based: [876, 1035]
  scrape(0-based): [867] 1-based: [868]
  scrape < acquire: True
  ```
- 判定：**成立**。Q-858 判据 3 命中链的「前台许可持有期内执行后台抓取」这一直接形态，在源码次序上已消除。

### 判据 2）两闸恢复「独立、不互相嵌套」：直接标记位成立；端到端留 JS 桥间接开口（部分成立 / 间接项挂账）

- 直接标记扫描（持有段 `:874` 到末次 release `:1035`，独立切片 874..1035）：
  ```
  held-region contains 'BackstageWebView(': False
  held-region contains 'getStrResponseAwait(': False
  held-region contains 'BackstageScrapeGate': False
  ```
- 其余五处前台宿主零直接命中（独立复算）：
  ```
  BookInfoActivity.kt markers: NONE
  WebViewActivity.kt markers: NONE
  WebViewLoginFragment.kt markers: NONE
  ReadRssActivity.kt markers: NONE
  VideoPlayerActivity.kt markers: NONE
  ```
- **未闭合的间接开口（本单必须点名，不算已收口）**：弹窗自有 WebView 在展示段注入 JS 桥。`initWebView` 由 `:900` 调用（已在 acquire 之后的持有段内），`:975-976` `WebJsExtensions(source, currentActivity, currentWebView, bookType, callback = this)` 并 `addJavascriptInterface(webJsExtensions, nameJava)`；`:978` 注入 `source`（nameSource）。`WebJsExtensions.kt:49` `request(funName, ...)` 按 `"connectAwait"/"getAwait"/"postAwait"/"webViewAwait"/"ajaxAwait"` 等分派到 `JsExtensions`：
  - `help/JsExtensions.kt:186` `AnalyzeUrl(...)` → `:188` `analyzeUrl.getStrResponse().body`；
  - `:206` `AnalyzeUrl(...)` → `:211` `analyzeUrl.getStrResponseAwait(...)`；
  - `:225` `AnalyzeUrl(...)` → `:231` `analyzeUrl.getStrResponseAwait(...)`；
  - `:296` `BackstageWebView(...)`；
  - `model/analyzeRule/AnalyzeRule.kt:187` `BackstageWebView(...)`。
  即：页面 JS 在持有前台许可的展示期经桥回调，仍可间接触发后台闸入口。此路径不在弹窗源码的三个标记字符串内，故 `CrossGateNestingContractTest` 的持有段扫描（判据 4）锁不到它。
- 该开口与写码方 `docs/修复-Q-868-...md §十.1` 自报「展示期 JS 桥间接链路未穷尽，待裁」一致；独立复核确认其真实存在，并非写码方臆造。
- 判定：**直接调用链两闸已不互相嵌套；端到端口径「持前台许可期间绝不进后台闸」尚未全收口**，间接链挂账待派单沿 `WebJsExtensions → JsExtensions / AnalyzeRule` 复核。

### 判据 3）许可配对无泄漏：静态配对闭环；异常链可达性属未验证项（静态成立，运行期待 CI/真机）

- 计数（独立复算）：
  ```
  count acquire: 1
  count release: 2
  ```
  - acquire 唯一一处：`:874`。
  - release 两处：`:876` 取消路径自归还（`if (!isActive) { ForegroundWebViewGate.release(); return@launch }`）；`:1035` `onDestroyView` 配对归还。
- 守卫闭环：字段 `:310` `private var foregroundPermitHeld = false`；取得许可且活跃后置 `:879` `foregroundPermitHeld = true`；teardown `:1034` `if (foregroundPermitHeld)` 守卫下才 `:1035 release()` 并 `:1036` 复位。未 acquire 的通路（抓取失败 / 源为 null / `!isActive` 取消自归还）标记保持 false，teardown 不误还一次。
- 取消路径推演：acquire 后 `!isActive` 先 release 再 `return@launch`，不置标记，teardown 守卫为 false，不多还；若 `acquire()` 挂起期自身被取消（未拿到许可），按 `ForegroundWebViewGate.kt:43` 口径不进 try、不多还——本单沿用该既有模式。
- **残留风险（沿用 Q-858 挂账，非本单新引入）**：弹窗仍走裸 acquire/release，未走 `withForegroundPermit` 的 finally 兜底；acquire 之后若协程抛异常，许可归还依赖 `onDestroyView` 必达，异常链 / 早期生命周期回调下的归还可达性静态不能证伪。
- 判定：**静态配对闭环、无多还；运行期泄漏 / 异常链可达性未验证**（列入未验证项）。

### 判据 4）契约测试真值：断言为真、非恒真空转、正向计数齐备；覆盖边界需点名（PASS-静态，覆盖有界）

- 文件：`app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`。
- 正向计数防空转（`:57-58`）：先断言源文件确含 `ForegroundWebViewGate.acquire()` 与 `getStrResponseAwait(`，删空 / 空文件会让这两条 `assertTrue` 先红，不会负向空转。
- 存在性校验（`:60-66`）：`acquireIndex >= 0`、`releaseIndex > acquireIndex`、`scrapeIndex >= 0`，索引取空不会静默成立。
- 次序断言（`:69-72`）：`scrapeIndex < acquireIndex`，与独立复算一致（867 < 873）。
- 持有段锁（`:75-81`）：`subList(acquireIndex, releaseIndex+1)` 拼接后逐项断言不含 `BackstageWebView(` / `getStrResponseAwait(`；独立复算两段扫描均 False，断言方向正确（不是把反向条件写反）。
- 配对计数（`:84-85`）：`assertEquals(1, acquire 计数)`、`assertEquals(2, release 计数)`，与源码实测 1 / 2 一致。
- 第二用例（`:89-98`）：五处宿主逐文件逐标记负向断言；独立复算五文件 NONE。
- 覆盖边界（必须写明）：
  - 测试标记仅 `BackstageWebView(` / `getStrResponseAwait(`，未含 `getStrResponse(`（`JsExtensions.kt:188` 即此入口），也未覆盖判据 2 所述 JS 桥间接分派链；它锁的是弹窗源码行内直接调用点，不是运行期调用栈。
  - 源码根双兜底 `File("src/main/java")` 不存在时回落 `app/src/main/java`（独立确认：仓内只有 `app/src/main/java`）；CI 单测工作目录下相对路径是否命中，待首跑确认。
- 判定：**测试非空转、断言为真、计数与源码吻合**；覆盖面限于弹窗源码直接标记，间接链不在内。

### 判据 5）不改公开签名 / ApiContract：改动面仅弹窗 + 新增测试；参照签名现行完好（diff 级未核）

- 改动面（`acceptance-evidence.py` 输出）：`BottomWebViewDialog.kt`（M）、`CrossGateNestingContractTest.kt`（? 新增）；`AnalyzeUrl.kt` / `BackstageWebView.kt` / 两闸 / `WebViewPool.kt` 不在本单改动集合。
- 现行公开签名核对（静态读源码）：
  - `AnalyzeUrl.kt:82-100` 主构造参数 `mUrl/key/page/.../source/.../coroutineContext/...` 与副构造 `constructor(mUrl: String)` 完好；`getStrResponseAwait(jsStr, sourceRegex, useWebView, isTest, skipRateLimit)` `:454-460` 完好。弹窗 `:867` `AnalyzeUrl(url, source = source, coroutineContext = coroutineContext)` 传的是既有具名参数，未引新签名。
  - `BackstageWebView.kt:54-68` 构造参数完好；`getStrResponse(): StrResponse` `:74` 完好。
  - 仓内 ApiContract 测试为 `JsSourceWebApiContractTest` / `ReviewWebApiContractTest` / `VerticalFrozenApiContractTest`，与本单两对象无咬合。
- 未做项：按禁令未跑 `git diff`，「签名逐字节未改」不能在本环境给 diff 证据；以改动文件集合 + 现行签名完好为准，diff 级一致性归 CI。
- 判定：**静态未见签名 / 可见性改动**；diff 级未核（未验证项）。

## 三、证据包原样贴入（§10）

`python3 data_scripts/acceptance-evidence.py --paths <弹窗.kt> <CrossGateNestingContractTest.kt>` 实跑要点：

- 改动面：弹窗 M（1385 行）；测试 ?（100 行，本轮新增）。
- 机检：`kotlin-syntax-lint.py` 两文件均 PASS（rc=0）；独立复跑 `KOTLIN-LINT: PASS（2 个文件）`。
- `check-onboarding.py` 报 ONBOARD FAIL，但命中条目全部是**他人在途报告**（`修复-Q-858` / `修复-Q-862` / `修复-Q-863` / `修复-Q-869` 缺回执或指纹过期）；**Q-868 本单报告未在失败清单内**，其回执指纹与磁盘 `--emit` 一致（`aed62135458c`）。按 R57 一条缺陷一单，这些他人挂账不在本单判低范围，仅在此登记交接。
- 编译面风险清单：弹窗 `:77` 引用 `ForegroundWebViewGate`（`:97` `isActive` 既有 import）；测试新增 `org.junit.Assert.*` / `java.io.File`；弹窗 1385 行 ≥ 600 行债务棘轮口径（历史存量，非本单新增行数）；测试文件为本轮新增。
- 三值建议由证据包给出 FAIL，但其触发源是上述他人报告的 ONBOARD 失败与新增文件启发式；本单按 §9 硬规结论封顶「有条件通过（编译面待 CI）」，不判 PASS。

## 四、Q-858 判据 3 收口认定

- Q-858 判据 3 原文命中链：`BottomWebViewDialog.kt:874` 持前台许可期间经 `AnalyzeUrl.kt:497` / `:509` → `BackstageWebView.kt:76` 进后台闸。
- **直接链路：已收口。** 抓取点 `:868` 前置于 acquire `:874`，持有段三标记零命中，五处宿主零直接入口。
- **端到端口径：未全收口。** 展示期 JS 桥（`:975-978` 注入，经 `WebJsExtensions.request` 分派到 `JsExtensions.kt:188/:211/:231/:296`、`AnalyzeRule.kt:187`）仍可在持前台许可期间间接进入后台闸；该路径本单未闭合，契约测试也未锁定。
- 结论定性：Q-868 对「源码直接调用点嵌套」判真收口；对「持许可期任何路径不进后台闸」判**部分收口，留间接开口**。

## 五、未验证项（显式，不写成已验证）

1. 编译面：未本地编译 / 未跑 JVM 单测 / 未真机；类型推断、重载解析、泛型约束、协程取消契约、测试源码根在 CI 工作目录下命中情况，只有云端 clean 编译 + `testAppDebugUnitTest` 全绿能判。
2. 运行期许可泄漏：裸 acquire/release 无 finally 兜底；异常链、早期生命周期回调、acquire 排队期销毁下的归还可达性，静态推演不能证伪。
3. JS 桥间接链：展示期页面 JS 经桥回调是否真实触发后台闸、触发频次与额度双占幅度，静态未穷尽，待派单沿桥复核；本单测试未覆盖。
4. 签名 diff 级一致性：未跑 `git diff`，`AnalyzeUrl` / `BackstageWebView` 签名逐字节未改以改动面 + 现行读码为准，待 CI diff 复核。
5. bootstrap 窗口前台软顶：推迟 acquire 后，慢抓取弹窗在取得展示许可前已占物理池实例，软顶未覆盖该窗口；并发真机时序待复核（写码方 §八.1 已登记边界）。
6. 真机观感 / 性能 / 首帧排队时序：按 L4 口径不计 FAIL，列待真机复核。

## 六、交接（本单未动手，挂给对应模块）

1. JS 桥间接进后台闸链路（判据 2 开口）：`WebJsExtensions.request` → `JsExtensions.ajax/connect/get/post/webView/ajaxAll/ajaxTestAll` / `AnalyzeRule` 内 `BackstageWebView`；建议独立派单复核弹窗展示期桥回调是否需纳入前台许可口径。
2. 六处裸 acquire/release 补 finally 兜底（沿用 Q-858 挂账 §九.2）。
3. 两闸 `Semaphore` 显式 `fair = true`（沿用 Q-858 挂账 §九.3）。
4. 他人在途报告 ONBOARD 失败 4 份（Q-858 / Q-862 / Q-863 / Q-869），归各写码方刷新回执与指纹。

## 七、复跑脚本与真实输出（可复验）

- 指纹：`python3 data_scripts/check-onboarding.py --emit` → 验收必读 `aed62135458c`。
- 静态复算：见判据 1 / 2 / 3 节独立脚本输出（acquire=1 于 874；release=2 于 876/1035；scrape=1 于 868；持有段三标记 False；五宿主 NONE）。
- 语法预检：`python3 data_scripts/kotlin-syntax-lint.py <弹窗.kt> <测试.kt>` → `KOTLIN-LINT: PASS（2 个文件）`。
- 证据包：`python3 data_scripts/acceptance-evidence.py --paths ...`（输出见 §三）。

## 1. 新发现问题

- **遗留条目**：现象＝运行期许可泄漏：裸 acquire/release 无 finally 兜底；异常链、早期生命周期回调、acquire 排队期销毁下的归还可达性，静态推演不能证伪。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「未验证项（显式，不写成已验证）」小节。处置：待裁（本报告未记录处置）。
- **遗留条目**：现象＝JS 桥间接链：展示期页面 JS 经桥回调是否真实触发后台闸、触发频次与额度双占幅度，静态未穷尽，待派单沿桥复核；本单测试未覆盖。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「未验证项（显式，不写成已验证）」小节。处置：已入队（已登记交对应模块/owner 处置）。
- **遗留条目**：现象＝签名 diff 级一致性：未跑 `git diff`，`AnalyzeUrl` / `BackstageWebView` 签名逐字节未改以改动面 + 现行读码为准，待 CI diff 复核。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「未验证项（显式，不写成已验证）」小节。处置：待裁（本报告未记录处置）。
- **遗留条目**：现象＝bootstrap 窗口前台软顶：推迟 acquire 后，慢抓取弹窗在取得展示许可前已占物理池实例，软顶未覆盖该窗口；并发真机时序待复核（写码方 §八.1 已登记边界）。根因＝本报告未单列根因，按现象原文登记。证据＝本报告「未验证项（显式，不写成已验证）」小节。处置：待裁（本报告未记录处置）。
