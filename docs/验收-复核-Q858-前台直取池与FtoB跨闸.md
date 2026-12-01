# 验收-复核-Q858 前台直取池独立额度闸 与 Q-868 F→B 跨闸阻断项

锚点卡：docs/锚点/Q-858-前台直取池额度闸.md

> 被验对象：工作区未入库快照（HEAD `78099c10`，工作区改动未暂存未推送，以工作区当前内容为准）。新增 `app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt`、`app/src/test/java/io/legado/app/help/http/ForegroundWebViewGateTest.kt`；改 `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`。
> 验收边界：只读验收，不改任何文件、不 git 写操作、不跑 gradle / gradlew / javac / kotlinc / JVM 单测；编译面一律待云端 CI。本单不复写 `docs/验收-复核-Q858-前台直取池额度闸.md`（上一版验收报告），其结论仅作待验主张清单，本单独立复核。

## 守则回执

- 指纹：docs/机制-验收代理必读.md=aed62135458c；docs/机制-总控必读.md=7b2382791fda；docs/机制-子代理必读.md=bb14d074664d；docs/机制-文档子代理必读.md=1ff00f64fac43；docs/规范-工作模范样板.md=6ed1f64fac43（命令：`python3 data_scripts/check-onboarding.py --emit`，本会话实跑输出）。
- 逐字引用 1：「对已完结的过程性内容（日志、流水、历史对话）才允许压缩概括。」（docs/机制-验收代理必读.md:22）
- 逐字引用 2：「无证据的销项视为未验，判 FAIL。」（docs/机制-验收代理必读.md:66）
- 逐字引用 3：「凡是**新增文件 / 拆分文件 / 新增 import / 改函数签名 / 改可见性**的单，验收结论最高只能到「有条件通过（编译面待 CI）」，**禁止判 PASS**。」（docs/机制-验收代理必读.md:89）
- 适用条款：独立性不采信写码方自评（§1）；规格 / 契约 / 判据三类逐字对照（§2）；数量与行号自己取数、给命令 + 真实输出（§3）；判据分层 L0/L1 静态、编译面交 CI（§4/§9）；每条销项给文件:行证据（§7）；测试假绿 / 死装饰 / 双源 / 未验证造假五类陷阱逐条查（§8）；证据包与编译面风险清单（§10）；禁本地编译（规范-工作模范样板 §1）。

## 机器头

- 被验 commit：工作区快照，HEAD `78099c10`（`git log --oneline -3` 实测首行 `78099c10 Q-865: 视觉槽内核(UserSkinPaths/Manifest/Slots + 9例单测) Wip:待独立验收`）。
- 总结论：**有条件通过（编译面待 CI）**；其中 Q-868「F→B 跨闸阻断项」**成立、未收口**。
- 判据 4 条：判据 1 PASS；判据 2 分层（闸类代码层 PASS，边界声明层 FAIL）；判据 3 FAIL（Q-868 阻断项成立）；判据 4 部分通过。
- 本单新引入缺陷：0；挂账 3 项（F→B 跨闸嵌套未收口、六处裸 acquire/release 无 finally 兜底、ViewModel/Model 间接链未穷尽）。

---

## 一、判据 1：前台直取池独立额度闸是否真实现 —— PASS（静态面）

- 前台闸持有独立私有信号量：`app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt:30` `private val permits = Semaphore(WebViewPool.CACHED_WEB_VIEW_MAX_NUM)`。
- 后台闸持有另一份独立私有信号量：`app/src/main/java/io/legado/app/help/http/BackstageScrapeGate.kt:27` `private val permits = Semaphore(WebViewPool.CACHED_WEB_VIEW_MAX_NUM)`。两份 `permits` 是不同 object 内的不同实例，不共享许可计数；前台取许可不占用后台池额度，反之亦然。
- 额度同源同档、无双写魔数：常量唯一定义在 `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt:39` `internal const val CACHED_WEB_VIEW_MAX_NUM = 3`；前台闸、后台闸、单测 `app/src/test/java/io/legado/app/help/http/ForegroundWebViewGateTest.kt:16` 均引用该常量，未出现第二份硬编码 3。
- 配对面在册：前台闸 `:33 acquire()` / `:36 release()` / `:39 tryAcquire()` / `:45 withForegroundPermit`；与后台闸 `:30` / `:33` / `:36` / `:42` 结构对称。
- 六处前台宿主均接前台闸（grep 实测，命令见 §五）：BookInfoActivity.kt:788、WebViewActivity.kt:119、WebViewLoginFragment.kt:91、ReadRssActivity.kt:183、VideoPlayerActivity.kt:408、BottomWebViewDialog.kt:809；后台唯一取池点 `BackstageWebView.kt:157` 仍归后台闸，未被前台闸重复套层。
- 额度算术：前台 3 + 后台 3 = 6 在飞档位；池侧 `WebViewPool.acquire`（`WebViewPool.kt:52-65`）闲置为空时按需 `createNewWebView()`，不在用实例上硬顶，两闸额度之和不会把实际 WebView 取空（静态推演，运行期待 CI/真机）。
- 保留项（非本判据 FAIL）：两闸 `Semaphore(permits)` 未显式传 `fair`，FIFO 公平性依赖 kotlinx-coroutines 默认值；与上一版验收报告 §十一-3 挂账一致。

## 二、判据 2：「两闸不互相嵌套、不重复套层」口径（ForegroundWebViewGate.kt:25）是否成立 —— 分层判定

- 口径原文位置：`app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt:24-25`：「边界：本闸只罩前台可见 WebView 屏幕；后台 JS 抓取仍走 [BackstageScrapeGate]，两闸不互相嵌套、不重复套层。」
- **闸类代码层：成立。** 实测 grep `ForegroundWebViewGate|BackstageScrapeGate`（`app/src/main/java/io/legado/app/help/http/`）：
  - `ForegroundWebViewGate.kt` 对 `BackstageScrapeGate` 的引用仅出现在 KDoc 注释 `:9` / `:13` / `:24`，无代码调用、无 import 后台闸；其 import 仅 `WebViewPool`（`:3`）与 `Semaphore`（`:4`）。
  - `BackstageScrapeGate.kt` 全文不引用 `ForegroundWebViewGate`；`BackstageWebView.kt:76` 只调后台闸 `BackstageScrapeGate.withScrapePermit`。
  - 两闸各自私有 `permits`，不存在互相 acquire / 互相包裹。
- **系统边界声明层：不成立。** 该 KDoc 把「两闸不互相嵌套」写成了跨宿主的边界承诺，但实际接线中存在「持前台许可期间再进后台闸」的路径（详见判据 3）。即：闸与闸之间代码上互不相套，但宿主把两份许可在同一条业务链路上先后持有，端到端构成跨闸嵌套。口径 :25 的后半句在当前工作区不被满足。

## 三、判据 3（重点 · Q-868）：BottomWebViewDialog 持前台许可期间是否经后台闸 —— 阻断项 **成立（未收口）**

### 3.1 命中链路（逐跳文件::符号 + 行号，均为本会话 Read 原文核对）

1. 前台许可取得：`app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:807` `viewLifecycleOwner.lifecycleScope.launch {` → `:809` `ForegroundWebViewGate.acquire()`；`:810` `if (!isActive)` 分支 `:811` 自归还后退出；`:814` `foregroundPermitHeld = true`；`:815` `setupDialogWebView(view)`。
2. 前台许可持有区间：全文件 `ForegroundWebViewGate.release()` 仅两处命中——`:811`（未持许可的取消分支自还）与 `:1033`（`onDestroyView` 内 `if (foregroundPermitHeld)` 守卫下归还，`:1034` 复位标记）。即许可从 `:809` 一直持有到弹窗视图销毁，中间不提前释放。
3. 后台抓取调用点：`BottomWebViewDialog.kt:831` `viewLifecycleOwner.lifecycleScope.launch(IO) {` → `:873` `AnalyzeUrl(url, source = source, coroutineContext = coroutineContext)` → `:874` `val html = args.getString("html") ?: analyzeUrl.getStrResponseAwait().body`。该调用在前台许可仍持有的窗口内执行。
4. 进入 AnalyzeUrl：`app/src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt:454` `suspend fun getStrResponseAwait(...)`，参数 `useWebView: Boolean = true`（`:457`）；`:461` `if (type != null)` 走字节通路提前返回；`:467` 经 `concurrentRateLimiter.withLimit` → `:472 executeStrRequest`；`:482` `if (this.useWebView && useWebView)` 为真时走 WebView 通路。
5. 实例化后台 WebView：POST 分支 `AnalyzeUrl.kt:497` `BackstageWebView(...).getStrResponse()`（`:505`）；GET/其余分支 `:509` `else -> BackstageWebView(...).getStrResponse()`（`:516`）。
6. 进后台闸：`app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:74` `getStrResponse()` 经 `withTimeout(timeout ?: 60000L)` → `:76` `BackstageScrapeGate.withScrapePermit {`；后台闸 `BackstageScrapeGate.kt:42` 包装器 `:43 acquire()`、`:47 finally release()`。
7. 后台实例取池：`BackstageWebView.kt:157` `WebViewPool.acquire(appCtx, forBackground = true)`，与弹窗前台实例 `BottomWebViewDialog.kt:820` `WebViewPool.acquire(requireContext())` 是两个不同实例。

### 3.2 阻断项判定

- **F→B 单向嵌套：成立。** 同一业务链路上先持前台许可（`ForegroundWebViewGate`），后取后台许可（`BackstageScrapeGate`）；后台抓取窗口内前后台各占一份额度，构成双占。
- **同时占用两份额度：成立。** 前台许可在 `onDestroyView`（`:1033`）前不归还；后台许可在 `withScrapePermit` 的 finally（`BackstageScrapeGate.kt:47`）内归还；两个归还口不同时，抓取窗口期内两份许可同时在持。
- **非循环等待死锁。** 静态扫描未见后台链路反向申请前台许可（B→F 零命中）；依赖方向 F→B 单向，不构成 F→B→F 循环等待。与上一版验收报告 §三、Q-868 派单口径一致：实质是与 `ForegroundWebViewGate.kt:25`「两闸不互相嵌套」声明抵触，叠加许可长持有双占额度，而不是自死锁。
- **进入条件（非全量必现，静态路径存在即阻断成立）**：`args.getString("html")` 为空（`:874` elvis 右侧才执行）；`AnalyzeUrl.type == null`（`:461` 不提前返回）；规则选项 `option.useWebView()` 置真（`AnalyzeUrl.kt:283` 写入字段 `:122`，且 `:482` 两个条件同时为真）；POST 分支未在 `:494` `shouldReturnRedirectBeforeWebView` 提前返回。任一条不满足则该次走 okhttp 直通或提前返回，不进后台闸；但满足条件的可达路径真实存在。
- **收口状态：未收口。** `docs/派单队列.md:831` Q-868 行状态 `PENDING`；`docs/派单台账.md:874` 状态 `⏸ 待回排`。工作区当前代码未见针对该阻断项的改动（dialog diff 仅 +21 行，全部为前台闸接线，见 §五 diff 输出）。

### 3.3 其余五处前台宿主的间接面

- 直接 grep `AnalyzeUrl|getStrResponseAwait|BackstageWebView` 于 `app/src/main/java/io/legado/app/ui`：五处宿主本体零直接命中后台闸入口；`WebViewModel.kt:78` / `:131` 两处 `getStrResponseAwait(useWebView = false)` 走 okhttp 通路，不进后台闸；`ReviewDetailDialog.kt:496/:622`、`ReadBookActivity.kt:2648/:2832` 同为 `useWebView = false`。
- 间接链未穷尽：`ReadRssActivity` 经 `ReadRssViewModel.kt:155` `Rss.getContent` → `app/src/main/java/io/legado/app/model/rss/Rss.kt:87 getContent` / `:99/:112 getContentAwait` / `:171 getContentResponse` / `:187 analyzeUrl.getStrResponseAwait()`（默认 `useWebView=true` 参数），存在第二条潜在 F→B 间接路径；该链路是否在持前台许可窗口内执行，静态不能闭环，列入未验证项。

## 四、判据 4：测试真值 —— 部分通过

- 测试件：`app/src/test/java/io/legado/app/help/http/ForegroundWebViewGateTest.kt`，`@Test` 共 4 条（`grep -c "@Test"` 实测 = 4），断言 8 处。
- 无恒真/空断言：grep `assertTrue(true)|assertFalse(false)|assertTrue(())` 零命中；8 处断言逐条为行为断言：
  - `:23` `assertFalse(...tryAcquire())` 满档后探测失败；
  - `:31` `assertFalse(...tryAcquire())` 同上；
  - `:36` `assertTrue(...tryAcquire())` 归还后容量恢复；
  - `:46` `assertTrue(BackstageScrapeGate.tryAcquire())` 占满前台后后台仍可取；
  - `:52` `assertTrue(ForegroundWebViewGate.tryAcquire())` 占满后台后前台仍可取；
  - `:65` `assertTrue(result.exceptionOrNull() === boom)` 异常原实例穿出；
  - `:68` `repeat(limit) { assertTrue(ForegroundWebViewGate.tryAcquire()) }` 异常路径无残留占用。
- 机检：`check-test-assert-truth.py` 实测 `TEST-ASSERT-TRUTH: PASS（扫描 699 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）`。
- 证伪力逐条判：
  1. `:19-26` 满闸用例：强。去掉容量约束改无限闸，`:23` 探测仍为 true，必红。
  2. `:29-40` 释放恢复用例：弱。无限闸下归还后 `tryAcquire()` 同样为 true，`:36` 不红；该用例不反证闸存在性与归还配对。
  3. `:43-55` 两闸互不占额：强。若两闸共享同一信号量，占满前台后后台 `tryAcquire()` 为 false，`:46` 红；反向 `:52` 同理。
  4. `:57-70` 异常不泄漏：中强。finally 漏还则残留 1 许可，`:68` 第三次探测失败即红；但只锁 `withForegroundPermit` 包装器，六处生产代码走裸 `acquire/release`，其异常配对无测试覆盖。
- **边界覆盖缺口（对应 Q-868）**：四条用例锁定了「两闸额度互不占」，但没有任何一条用例静态或行为锁定「持前台许可期间不再进入后台闸」。F→B 嵌套边界在测试面无守护。
- 测试未在本机执行（禁本地编译）；JVM 下是否全绿、协程取消路径真值，以云端 CI `testAppDebugUnitTest` 为准。

## 五、机检实跑输出（命令 + 真实输出）

- 指纹与回执：

```
$ python3 data_scripts/check-onboarding.py --emit
（emit 输出指纹行）
- 指纹：docs/机制-总控必读.md=7b2382791fda；docs/机制-子代理必读.md=bb14d074664d；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f64fac43；docs/规范-工作模范样板.md=6ed1f64fac43
```

- 前台闸接线全仓回读：

```
$ grep -rn "ForegroundWebViewGate" app/src/main/java
BottomWebViewDialog.kt:77(import) / :809 acquire / :811 release / :1033 release
VideoPlayerActivity.kt:47(import) / :408 acquire / :410 release / :849 release
ReadRssActivity.kt:45(import) / :183 acquire / :185 release / :546 release
WebViewLoginFragment.kt:25(import) / :91 acquire / :93 release / :196 release
WebViewActivity.kt:29(import) / :119 acquire / :121 release / :395 release
BookInfoActivity.kt:58(import) / :788 acquire / :790 release / :1642 release
ForegroundWebViewGate.kt:27(object 定义)
```

- 后台闸 / 后台 WebView 入口回读：

```
$ grep -rn "BackstageScrapeGate|BackstageWebView\(" app/src/main/java
AnalyzeUrl.kt:497 / :509 BackstageWebView(
BackstageWebView.kt:54 class / :76 BackstageScrapeGate.withScrapePermit {
BackstageScrapeGate.kt:24 object
JsExtensions.kt:296 / :329 / :364 BackstageWebView(
AnalyzeRule.kt:187 BackstageWebView(
CodeEditViewModel.kt:240 BackstageWebView(
```

- 本单三件 Kotlin 语法预检（逐文件实跑）：

```
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt
KOTLIN-LINT: PASS（1 个文件）
$ python3 data_scripts/kotlin-syntax-lint.py app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt
KOTLIN-LINT: PASS（1 个文件）
$ python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/help/http/ForegroundWebViewGateTest.kt
KOTLIN-LINT: PASS（1 个文件）
```

- 测试断言真值：

```
$ python3 data_scripts/check-test-assert-truth.py
TEST-ASSERT-TRUTH: PASS（扫描 699 个测试文件，REFLECT/RAWSOURCE/EMPTYASSERT 三类 0 命中）
```

- 组合覆盖：

```
$ python3 data_scripts/check-combo-coverage.py
COMBO-COV: PASS（关键对 27 条，缺陷 9 条均已落层归因）
```

- 棘轮债务：

```
$ python3 data_scripts/debt-ratchet.py
FAIL 债务增长：oversized_warn 由 50 增到 51
FAIL 债务增长：wip 由 2 增到 3
RATCHET: FAIL（债务只许减不许增；确需上调跑 --upgrade-baseline 并写进事故复盘）
```

  归属说明：该闸只输出聚合计数、无逐文件命中清单；工作区在飞改动十余件（git status 实测 M/?? 多文件），不能据此判定增量由本单三件引入，挂账待主控按台账定位。

- 跨模块闸：`python3 data_scripts/cross-module-guard.py` 两次超时未取得结论（`timeout` 退出码 124），不判 PASS 也不判 FAIL，列未验证项。
- 证据包：`python3 data_scripts/acceptance-evidence.py --paths <本单三件>` 两次超时退出码 124（全仓扫描在本共享环境内挂起）；`--selftest` 实跑 `ACCEPTANCE-EVIDENCE-SELFTEST: PASS`，闸本体存活。证据块以本报告 §五手动 constituent 输出替代，不替证据包背书。
- 弹窗 diff 面（只读 `git diff --stat` / `git diff`）：

```
$ git diff --stat app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt
.../BottomWebViewDialog.kt | 21 +++++++++++++++++++++
1 file changed, 21 insertions(+)
$ git diff <该文件> | grep -E "^[+-].*(ForegroundWebViewGate|foregroundPermitHeld|getStrResponseAwait|AnalyzeUrl)"
+import io.legado.app.help.http.ForegroundWebViewGate
+    private var foregroundPermitHeld = false
+            ForegroundWebViewGate.acquire()
+                ForegroundWebViewGate.release()
+            foregroundPermitHeld = true
+        if (foregroundPermitHeld) {
+            ForegroundWebViewGate.release()
+            foregroundPermitHeld = false
```

  `getStrResponseAwait` / `AnalyzeUrl` 行不在 +/- 集内，属改造前既有调用；本单 diff 只加前台闸接线。

## 六、编译面风险清单（§9，本单新增/改动符号逐个列）

- 新增 `ForegroundWebViewGate.kt`：import `io.legado.app.help.webView.WebViewPool`、`kotlinx.coroutines.sync.Semaphore`；`internal object`；对外面 `suspend acquire()` / `fun release()` / `internal tryAcquire()` / `suspend inline withForegroundPermit`。
- 新增 `ForegroundWebViewGateTest.kt`：import `WebViewPool`、`runBlocking`、`assertFalse`、`assertTrue`、`Test`；同包引用 `BackstageScrapeGate`（internal，同 app 模块测试源集可见性按 Kotlin 模块规则成立）。
- 改动 `BottomWebViewDialog.kt`：新增 import `:77 ForegroundWebViewGate`；新增字段 `:309 foregroundPermitHeld`；三处调用 `:809` / `:811` / `:1033`。
- 跨文件调用：前台闸 ↔ 六个前台宿主，同模块 app 内；无跨包 public 暴露 internal 类型；无搬迁候选。
- 若 CI 会怎么红（推演）：测试源集访问 internal 闸若被模块分隔配置拦截，报可见性错误；`Semaphore` 挂起方法在非 suspend 上下文误用会报编译错；`:873` 裸 `coroutineContext` 解析为 `CoroutineScope.coroutineContext`，若作用域 receiver 推断失败报未解析引用。以上均为静态启发式不可判项，交云端 clean 编译。

## 七、返工要求（对应 Q-868，可测、可复验）

1. F→B 跨闸嵌套收口（阻断项，对应判据 3）：评估 `BottomWebViewDialog` 在 `getStrResponseAwait()` 抓取窗口内是否必须持有前台许可；可选方向——后台抓取段不跨调用持前台许可（先取后台内容、拿到 html 后再取前台许可挂屏），或弹窗内二次取池改走既有实例复用；收口后补一条静态扫描或单测锁定「持前台许可期间不再进入 `BackstageScrapeGate`」。复验口径：`grep` 链路下不再出现前台许可持有区间内的 `BackstageWebView` 实例化；新增用例在持前台许可占满时，后台闸探测不受前台占用反证。
2. 裸配对补兜底：六处宿主改走 `withForegroundPermit {}` finally 包装，或在 teardown 口补异常可达性断言；消除「销毁口未走到即许可残留」的静态残留风险。
3. 公平性显式化：两闸构造显式写 `Semaphore(permits, fair = true)`，避免库默认值翻转后 FIFO 声明落空。
4. 间接链穷尽：对 `ReadRssActivity → Rss.getContent → Rss.kt:187` 等 ViewModel/Model 间接链补一次静态走查，确认是否存在第二条持前台许可进后台闸的路径，纳入 Q-868 收口范围。

## 八、未验证项（显式登记）

- 未本地编译、未跑 JVM 单测、未真机运行；类型推断、重载解析、泛型约束、协程契约、组合期咬合只有云端 clean 编译 + `testAppDebugUnitTest` 全绿能判，本单不替 CI 背书。
- `cross-module-guard.py` 超时未出结论；`acceptance-evidence.py` 全量超时，三值建议未由证据包机器生成；本报告结论基于手动 constituent 静态核查。
- 满档排队首帧时序、满档排队期早期生命周期回调空安全、异常链下 teardown 口是否必达，静态推演不能证伪，待 CI / 真机。
- ViewModel / WebView 回调 / JS 桥中间接进入后台闸的链路未穷尽（见 3.3）；`JsExtensions.kt:296/:329/:364`、`AnalyzeRule.kt:187`、`CodeEditViewModel.kt:240` 三处后台入口与前台宿主的调用归属未在本单逐跳走查。
- `debt-ratchet` 两处计数增长的逐文件归属未定位。
- 真机观感 / 性能 / GLES 不在本单判据范围，按 L4 解除口径不据此判 FAIL。

## 九、新发现问题（带处置状态词）

- F→B 跨闸嵌套：`BottomWebViewDialog.kt:874` 持前台许可期间经 `AnalyzeUrl.kt:497` / `:509` 进入 `BackstageWebView.kt:76` 后台闸，与闸面 `ForegroundWebViewGate.kt:25` 声明抵触 —— 对应 Q-868，PENDING 未收口，（处置：待裁，本报告未记录处置）
- 六处裸 acquire/release 无 finally 兜底：异常配对依赖销毁口必达 —— 已入队（沿用上一版验收 §九-2）。
- fair 未显式传参：两闸依赖库默认 `fair=true` —— 已入队。
- 许可生命周期覆盖整屏：前台许可从取池持有到销毁，期间间接后台抓取长持有双占 —— 待裁。
- 证据包 / 跨模块闸在本环境超时：非代码缺陷，属共享仓扫描性能问题 —— 已登记，待环境复测，（处置：待裁，本报告未记录处置）
