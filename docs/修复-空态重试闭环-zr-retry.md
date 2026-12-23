# 修复 · 空态「重试一次」闭环：retryable 布尔接成可点入口

分支：`wip/zr-retry`（基线 `075828b3a`）。范围：`app/src/main/java`、`app/src/test/java` 下 `ui/book/read/ink`，外加本 README / docs。

## 一、问题

`InkTextPageSurface` 空态层只渲染标题 + 说明两行纯文字；`InkEmptyStates.InkEmptyHint.retryable` 已把
`LayoutFailed` 与 `fallback` 标为 true，但界面上没有任何可点重试——文案写着「重试一次」却没有入口。

## 二、改动清单（文件 → 为什么改）

- `ReaderShellHost.kt:86`：桥接协议新增 `fun retryTextPage()`。契约不变式不变：签名不带 Context / Activity /
  View，不持有章 / 页 / 进度第二份镜像。
- `InkReadController.kt:982`：`override fun retryTextPage()` 实现。走既有进章通道
  `openChapter(ReadBook.durChapterIndex, ReadBook.durChapterPos)`（控制器封装见 `:264` →
  `ReadBook.openChapter`，`model/ReadBook.kt:1114`）；书未打开静默返回，章号越界由
  `ReadBook.openChapter` 内部 `index < chapterSize` 闸拦住。不另造第三条载入路径。
- `InkEmptyRetry.kt`（新增）：纯 JVM 件。`InkEmptyRetryPolicy.visible(hint)` 只消费 `retryable`
  布尔做可见性裁决（归类语义仍唯一在 `InkEmptyStates`，本件不改归类）；`InkRetryGate` 点击节流闸，
  `tryFire()` 在途返回 false、`reset()` 状态回源后放行下一次。
- `InkTextPageSurface.kt`：空态层在 `visible(hint)` 为 true 时挂 `RetryEntry` 可点入口；false 三态
  绝不渲染。闸在回调路径上先拦一道：`if (gate.tryFire()) host.retryTextPage()`。
  - 样式：D20 色板 `palette.gold` 暖金 1dp 描边 + 12dp 圆角，热区 `heightIn(min = 48.dp)`，无裸 hex。
  - 防重复：在途按钮 disabled 并显示「重试中…」；`LaunchedEffect(state, pageTick)` 回源复位；
    另有 2s 宽限兜底（`RETRY_GRACE_MS`），重试仍失败、归类未变时入口不被永久卡死。
  - 无障碍：`Role.Button` + 固定播报文案 `InkEmptyRetryPolicy.RETRY_CONTENT_DESC = "重试载入本章"`，
    TalkBack 可聚焦朗读；在途文案只改视觉，不改播报。
- `GestureRouterTest.kt:76` / `ViewGestureBridgeTest.kt:73`：两个 `FakeHost` 桩补 `retryTextPage()`
  空实现，防接口扩充击穿测试编译。
- `InkEmptyRetryTest.kt`（新增）：纯 JVM 单测（见 §四）。
- `README.md`：文件清单与宿主接入清单补新缝 / 新件一行。

## 三、重试实际走到的既有载入通道（证据行号）

1. 空态层点击：`InkTextPageSurface.kt:155` `host.retryTextPage()`。
2. 控制器实现：`InkReadController.kt:982-986` → `openChapter(ReadBook.durChapterIndex, ReadBook.durChapterPos)`。
3. 控制器进章封装：`InkReadController.kt:264-270` → `ReadBook.openChapter(...)`。
4. 既有载入链：`model/ReadBook.kt:1114-1162` `loadContent(resetPageOffset = true)`，正文就绪由
   `CallBack.upContent / pageChanged / contentLoadFinish` 回灌（`InkReadActivity.kt:248-274`），
   宿主 `refreshFromReadBook()` → `controller.syncChapterFromReadBook()` 重排壳视图。

未新建第二套载入路径；未改 `InkEmptyStates` 归类语义；未碰 VerticalPageView / NightPaper / InkIconSet /
InkOfflinePolicy / HorizontalEmptyStates / OpenBudget。

## 四、单测清单（`InkEmptyRetryTest.kt`，JUnit4 纯 JVM）

- `retryable 提示才出现入口，不可重试态不出现`：LayoutFailed true；NoBook false。
- `不可重试三态都不出入口`：NoBook / NoChapter / EmptyContent 逐一断言 false。
- `就绪态 hint 为 null 不出入口`。
- `兜底文案可重试`：fallback 可见性 true。
- `点击一次只回调一次，连点不重复触发载入`：计数桩连点 3 次，`retryCalls == 1`，闸保持 pending。
- `重试中再点不重复回调，复位后允许下一次重试`：在途二次 `tryFire()` false；`reset()` 后放行。

## 五、实现类清单与缺口排查

接口 `ReaderShellHost`（`ReaderShellHost.kt:23`）全部实现方枚举（`rg -l 'ReaderShellHost' -g '*.kt' app/src`）：

- 主实现：`InkReadController.kt:89` —— `retryTextPage()` 已实现（`:982`）。
- 壳侧委托包装：`InkReaderShell.kt:242` `object : ReaderShellHost by host` —— 接口方法经 `by host`
  委托自动下沉控制器，无需逐条覆写。
- 测试桩：`GestureRouterTest.kt:27`（覆写在 `:76`）、`ViewGestureBridgeTest.kt:29`（覆写在 `:73`）、
  `InkEmptyRetryTest.kt:94` `CountingHost`（覆写在 `:97`）。
- app/src 之外（screenshot / modules / src）0 命中。

**缺口清单：无。** 新接口方法在所有实现方 / 测试桩均已配对。

## 六、未验证项（交云端 CI）

- 未本地编译（禁 gradle / kotlinc / assemble）；类型推断、重载解析、Compose 语义节点只有编译器 /
  真机可判。
- 真机行为：48dp 热区落点、TalkBack 聚焦播报、在途宽限复位后的二次重试，待真机与云端 CI 复验。

## 新发现问题

> 本节按 CI `PROBLEM-FINDING` 门禁口径补齐。只记本轮动手时新发现、且原派单范围外的项。

- P1 · 「有空态 + 有重试按钮」不等于「点了真重试」：初版把重试入口摆在文字面上，但壳层没有对外暴露发起重载的通道，
  按钮点了会静默不动。补 `ReaderShellHost.retryTextPage()` 并走既有 `openChapter` 通道后才闭环（已闭环）。这类「假按钮」
  在截图上完全看不出来，只能靠走查调用链发现，评审要按此口径查。
- P1 · 2s 宽限复位不感知载入完成：慢重载（大章 / 弱网）里用户可在 2s 后再点一次，造成二次 `openChapter` 叠加。
  属残留风险，已记账（已入队）；若要彻底消掉，复位应挂到「内容回源完成」回调，而不是纯计时。
- P2 · `clearAndSetSemantics` 与重试按钮同屏时，若把它上提到外层 Box，会把按钮从语义树清掉（读屏点不到）。
  现实现只在空态文案节点上用，合并评审时不得上提（已处置：守住不上提）。
