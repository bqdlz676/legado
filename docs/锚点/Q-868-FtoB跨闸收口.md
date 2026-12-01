# 锚点卡 · Q-868 F→B 跨闸收口（功能 F：运作层资源约束，不改视觉参数、不改业务语义）

> 任务来源：Q-858 验收判据 3 判 FAIL——`BottomWebViewDialog` 持有 `ForegroundWebViewGate` 许可期间，经 `AnalyzeUrl.getStrResponseAwait` → `BackstageWebView.getStrResponse` 进入 `BackstageScrapeGate`，与「两闸不互相嵌套、不重复套层」口径抵触。
> 文件域：`app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt`（改）、`app/src/test/java/io/legado/app/help/http/CrossGateNestingContractTest.kt`（新增）；本卡与 `docs/修复-Q-868-FtoB跨闸收口.md`。
> 红线：不动两闸 / `BackstageWebView` / `AnalyzeUrl` / `WebViewPool` 既有逻辑与公开签名；不留兼容层；禁本地编译；不 commit / push。

## 一、逐字引文（文件::符号，全路径）

- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:806`：`override fun onViewCreated(...)`；移除 bootstrap 期前台许可预占，直接 `setupDialogWebView(view)`。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:810`：`setupDialogWebView(view)`；抓取协程在方法内部自有 `launch(IO)`，主线程调用与原 launch 内调用等价。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:868`：`analyzeUrl.getStrResponseAwait().body`；后台抓取调用点，位于前台 acquire 之前。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:874`：`ForegroundWebViewGate.acquire()`；展示阶段开始才取前台许可。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:876`：`ForegroundWebViewGate.release()`；`!isActive` 取消路径自归还。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:879`：`foregroundPermitHeld = true`；许可持有标记置位。
- `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:1034`：`if (foregroundPermitHeld) {`；`onDestroyView` 配对归还口，标记守卫，不误还。
- `app/src/main/java/io/legado/app/help/http/CrossGateNestingContractTest.kt:75`：持有段（acquire 到最后一次 release）内不含 `BackstageWebView(` / `getStrResponseAwait(` 的结构断言。
- `app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:76`：`BackstageScrapeGate.withScrapePermit {`；后台闸接入点（对照锚点，本单未改）。
- `app/src/main/java/io/legado/app/help/http/ForegroundWebViewGate.kt:25`：「两闸不互相嵌套、不重复套层」；收口后回归该口径。

## 二、机械判据（全部可被 grep / 实跑命中）

1. 次序锁定：`grep -n "getStrResponseAwait(\|ForegroundWebViewGate.acquire()" app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt` 命中抓取点行号 < acquire 行号。
2. 持有段干净：acquire 行到最后一次 release 行之间的源码段不含 `BackstageWebView(` / `getStrResponseAwait(`。
3. 配对计数：弹窗内 `ForegroundWebViewGate.acquire()` 计数 1；`ForegroundWebViewGate.release()` 计数 2（取消自归还 + teardown 配对归还）。
4. 其余五处前台宿主零后台入口：`grep -nE "AnalyzeUrl|getStrResponseAwait|BackstageWebView"` 在 BookInfoActivity / WebViewActivity / WebViewLoginFragment / ReadRssActivity / VideoPlayerActivity 零命中。
5. 机检：`kotlin-syntax-lint.py` 对生产件 + 测试件 PASS；`check-ext-imports.py` PASS；`check-orphan-entries.py` 无新增孤儿。

## 三、口径与取舍

- 选型 A（后台抓取全程不持前台许可）：许可起算时点后移到展示阶段；不选 B（复用前台实例抓后台），避免改公开签名与污染待展示页面状态。
- 两闸额度、独立 Semaphore、FIFO 排队、超时预算口径均不变；本单只移动弹窗前台许可的起算时点。
- 错误展示页通路不 acquire 前台许可；属瞬态兜底展示，不进后台闸。

## 四、兜底边界

- 抓取期间销毁弹窗：协程取消传播，未走到 acquire，标记保持 false，teardown 只还池实例。
- acquire 排队期被取消：沿用 `!isActive` 自归还；acquire 本身被取消时未持许可，不多还一次。
- bootstrap 窗口前台软顶未覆盖：慢抓取弹窗在展示许可起算前已持物理实例；池侧按需新建从不拒绝，该窗口只覆盖单次后台抓取。
