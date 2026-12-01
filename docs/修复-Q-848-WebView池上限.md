锚点卡：docs/锚点/Q-848-WebView池上限.md
任务号: Q-848
线=功能 F（运作层资源约束，不改视觉参数、不改业务语义）
改动文件: `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt`（+3/-2，214 行 ≤600）；`docs/锚点/Q-848-WebView池上限.md`（新增）；本报告；`docs/派单队列.md`、`docs/派单台账.md` 各追一行。
未验证项: 未本地编译（禁跑 gradlew / gradle / javac / kotlinc）；未跑真机与单元测试；运行期真值以云端 CI 为准；内存差值未做 Profiler 实测，仅给定性口径与量级说明。

# 修复回执 · Q-848 WebView 池上限收敛到 3

## 总结论

**PASS（静态自检六项通路全过，编译面待 CI）**：`WebViewPool` 池子总容量由 `max(AppConfig.threadCount / 10, 5)`（默认线程数 32 下实为 5）收敛为固定 `3`；回收判定行、公开签名、时钟注入、超时常量、闲置超时口径全部零改动。池只承担闲置实例复用缓存，不是并发额度——在用实例由 `acquire` 按需新建，不受容量上限约束。

## 一、任务与范围

任务来源：`docs/排期-功能先行清单-2026-11-30.md:18`「D23 架构优化子项：WebView 池 max3、ContextAnchor 同步、6 个 CI bench。边界：只动池化与 bench，不动业务语义。」本单只做其中 WebView 池上限一项，单文件。

文件域（铁律：只碰下列文件，其余只出回执）：

1. `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt`：常量定义与一处失效 import。
2. `docs/锚点/Q-848-WebView池上限.md`、本报告、队列/台账各一行。

硬约束核对：不动 `acquire`/`release` 签名；不动 `lastUseTime`、`IDLE_TIME_OUT*`、`delay(30_000)`、`clock.nowMillis()`；不改 `AppConfig.threadCount` 语义与其他读取方；未新增配置开关；无 internal import；无内联 8 位十六进制；未 commit / push。

## 二、改动清单（文件:行 + before/after）

### 2.1 `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt`

**改前（`WebViewPool.kt:25`，旧 import）**：

```kotlin
import java.util.Stack
import kotlin.math.max
import kotlin.random.Random
```

**改后（`:24-25`，移除仅旧公式使用的 `kotlin.math.max`）**：

```kotlin
import java.util.Stack
import kotlin.random.Random
```

**改前（`WebViewPool.kt:37`，旧常量）**：

```kotlin
private val CACHED_WEB_VIEW_MAX_NUM = max(AppConfig.threadCount / 10, 5) // 池子总容量（闲置+使用）
```

**改后（`WebViewPool.kt:36-38`，固定 3）**：

```kotlin
// Q-848：容量固定 3。池只承担闲置实例复用缓存，不是并发额度（在用实例由 acquire 按需新建、不受此上限约束）；
// 与 threadCount 解耦，避免低线程数下缓存槽被压到 1 造成频繁新建/销毁；旧下限 5 不再保留。
private const val CACHED_WEB_VIEW_MAX_NUM = 3
```

**判定行逐字未改（`WebViewPool.kt:109`）**：

```kotlin
if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size) {
```

### 2.2 选型理由：固定 3，而非 `min(max(threadCount / 10, 1), 3)`

- 池容量管的是**闲置复用缓存槽**，不是并发额度。`acquire` 在闲置为空时无条件走 `createNewWebView()`（`WebViewPool.kt:62`），从不因 MAX 等待或拒绝；在用数量本来就不受 MAX 约束。把缓存槽绑到 `threadCount/10` 是把「网络/解析协程并发旋钮」和「闲置缓存大小」两个不同语义耦在了一起。
- 公式方案存在低线程数悬崖：`threadCount=1` 时 `1/10=0`，`max(0,1)=1`，缓存只剩 1 槽，第二个并发 JS 抓取每次都要新建再销毁；固定 3 在任何线程数档位下都保留 3 个闲置槽，无此悬崖。
- 公式方案在 `threadCount=999`（`OtherSection.kt:194` 用户可调上限）时 `999/10=99`，虽有 `min(...,3)` 封顶，但保留耦合本身没有收益；固定 3 与规格「max3」字面一致，口径最直白。
- 未保留可配置项：本单不新增无人读的开关；`AppConfig.threadCount` 仍是活跃配置（其他读取方在册，见第三节），不属于孤儿配置。

### 2.3 回收判定在 MAX=3 下的自洽推演

判定式：`idlePool.size >= MAX - inUsePool.size`（`WebViewPool.kt:109`）。

| `inUsePool.size` | 右式 `3 - inUse` | 判定含义 |
|---|---|---|
| 0 | 3 | 闲置满 3 才销毁归还实例 |
| 1 | 2 | 闲置满 2 销毁 |
| 2 | 1 | 闲置满 1 销毁 |
| 3 | 0 | `idle.size >= 0` 恒真，归还即销毁 |
| ≥4 | 负数 | `idle.size >= 负数` 恒真，归还即销毁 |

- 右式为 0 或负数时含义「一律销毁」，是**期望行为**：在用已占满（或超出）预算时，归还实例不再占闲置槽。
- **不加 `coerceAtLeast(0)`**：`idlePool.size` 恒非负，Int 与负数比较不报错；`size >= 负数` 与 `size >= 0` 同为恒真，语义完全等价，clamp 是冗余变换。此外测试 `app/src/test/java/io/legado/app/help/webView/WebViewPoolReleaseContractTest.kt:31` 以该判定行源码串做 `substringAfter` 逐字锚点，改动表达式会破坏既有契约锁；无收益反增测试面风险，故判定行原样保留。

### 2.4 容量下调后既有闲置实例的处置结论

**结论：不做主动超额裁剪，随自然回收即可。**

- 池态纯内存：`idlePool`/`inUsePool` 是 `object` 单例内的内存集合，不持久化；APK 升级或安装杀进程，新进程 `idlePool` 为空，不存在「旧容量遗留的超额闲置实例」跨版本存活。
- 单进程内 MAX 在对象初始化后恒定，运行中不会从 5 降到 3，不存在会话内溢出事件。
- 既有两条通路兜底：归还时池满即销毁（`WebViewPool.kt:109-112`）；30 秒清理定时器回收超时闲置（`WebViewPool.kt:177` 周期、`:183-200` 清扫，`IDLE_TIME_OUT` 5 分钟 / `IDLE_TIME_OUT_LAST` 30 分钟，`:39-40`）。
- 备选实现（仅记录，不入生产；若未来容量改为运行时可配再用）：在 `synchronized(this@WebViewPool)` 内先 `idlePool.toList()` 快照，按 MAX 保留最近 N 个、其余从 `idlePool` 移除后 `destroy()`；`inUsePool` 成员绝不触碰；`destroy()` 包 `try/catch`（沿用 `:195-199` 口径）；重复执行只处理当前闲置超额部分，天然幂等。

## 三、grep 证据（回源原文）

### 3.1 常量与旧公式清零

```
$ grep -n "CACHED_WEB_VIEW_MAX_NUM" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt
38:    private const val CACHED_WEB_VIEW_MAX_NUM = 3
109:            if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size) {

$ grep -n "threadCount / 10\|, 5)\|kotlin.math" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt
（零命中）
```

### 3.2 全仓容量假设反查

```
$ grep -rn "CACHED_WEB_VIEW_MAX_NUM" app/src
app/src/main/java/io/legado/app/help/webView/WebViewPool.kt:38:    private const val CACHED_WEB_VIEW_MAX_NUM = 3
app/src/main/java/io/legado/app/help/webView/WebViewPool.kt:109:            if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size) {
app/src/test/java/io/legado/app/help/webView/WebViewPoolReleaseContractTest.kt:31:            "if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size)"
```

测试一处为源码串文本锁，只定位释放路径结构，不锁定容量数值。

### 3.3 调用点与跨模块影响面

```
$ grep -rn "WebViewPool.acquire\|WebViewPool.release" app/src/main/java
app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:154:        val pooledWebView = WebViewPool.acquire(appCtx, forBackground = true)
app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:185:        released?.let { WebViewPool.release(it) }
app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:705:                val pooledWebView = WebViewPool.acquire(this)
app/src/main/java/io/legado/app/ui/book/info/BookInfoActivity.kt:1616:        pooledWebView?.let { WebViewPool.release(it) }
app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt:111:        pooledWebView = WebViewPool.acquire(this)
app/src/main/java/io/legado/app/ui/browser/WebViewActivity.kt:373:        WebViewPool.release(pooledWebView)
app/src/main/java/io/legado/app/ui/login/WebViewLoginFragment.kt:83:        val webView = WebViewPool.acquire(requireContext()).let {
app/src/main/java/io/legado/app/ui/login/WebViewLoginFragment.kt:174:        pooledWebView?.let { WebViewPool.release(it) }
app/src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt:177:        pooledWebView = WebViewPool.acquire(this)
app/src/main/java/io/legado/app/ui/rss/read/ReadRssActivity.kt:526:        WebViewPool.release(pooledWebView)
app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt:325:                val pooledWebView = WebViewPool.acquire(this)
app/src/main/java/io/legado/app/ui/video/VideoPlayerActivity.kt:823:        pooledWebView?.let { WebViewPool.release(it) }
app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:803:        pooledWebView = WebViewPool.acquire(requireContext())

$ grep -n "WebViewPool" app/src/main/java/io/legado/app/help/storage/LanBackupTransfer.kt
（零命中，rc=1）
```

### 3.4 规模与 diff

```
$ wc -l app/src/main/java/io/legado/app/help/webView/WebViewPool.kt
214 app/src/main/java/io/legado/app/help/webView/WebViewPool.kt

$ git diff --numstat -- app/src/main/java/io/legado/app/help/webView/WebViewPool.kt
3	2	app/src/main/java/io/legado/app/help/webView/WebViewPool.kt
```

## 四、二阶影响自查（逐条结论 + 证据）

### 4.1 并发抓取：默认线程数下是否会把 WebView 全部占用、导致每次新建再销毁

**结论：不会出现池上限导致的强制新建/销毁循环；峰值并发下的实例数量与旧版相同，差别只在释放后保留几个闲置复用。**

- `threadCount` 默认 32：`app/src/main/java/io/legado/app/help/config/AppConfig.kt:422` `get() = appCtx.getPrefInt(PreferKey.threadCount, 32)`；用户可调区间 1..999：`app/src/main/java/io/legado/app/ui/config/sections/OtherSection.kt:194`。
- 旧容量在默认值下 = `max(32/10=3, 5) = 5`；新容量 = 3。
- 抓取扇出在 `app/src/main/java/io/legado/app/model/webBook/BookContent.kt:112` `.mapAsync(AppConfig.threadCount)`，但 WebView 实例只在规则需要 JS 渲染时经 `BackstageWebView.kt:154` 获取；普通 HTTP 源不触 WebView 池。
- 关键推演：`acquire` 从不检查 MAX（`WebViewPool.kt:51-63`，闲置空即 `createNewWebView()`），**在用实例数量不受池上限约束**。突发 N 个 JS 源并发，新旧容量下都存在 N 个在用实例；上限只决定归还后留几个闲置槽。
- 唯一退化场景：一波 ≥5 个 WebView 用完释放，旧版留 5 个闲置、新版只留 3 个，多出的 2 个归还即销毁；若短时间内再来一波同量级 JS 解析，这 2 个需重新新建。代价是 2 次 WebView 初始化，收益是少 2 个常驻闲置实例；后台 JS 源场景冷启动本就要新建，缓存命中只省后续复用，3 个缓存槽位覆盖常见的「单个后台 WebView 交替使用 + 前台阅读/RSS/登录页」并发形态。

### 4.2 内存收益：3 个 vs 5 个常驻的估算差异

**结论：闲置常驻减少 2 个缓存位；峰值在用内存不受影响；具体 MB 数不编，待真机 Profiler 实测。**

- 口径：一个 Android WebView 实例持有 View 树、`WebSettings`、内核连接与渲染进程；回收后加载 `about:blank`（`WebViewPool.kt:28` `BLANK_HTML`），DOM/JS 堆已清空，但原生视图与内核连接对象仍驻留。
- 差值定性：常驻闲置实例 5 → 3，少 2 个缓存位；闲置驻留内存下降约「2 × 单实例闲置驻留」量级。每个实例具体占多少 MB 与系统版本、内核实现有关，本单禁本地编译、未跑真机，不给未实测的数字。
- 峰值内存：在用实例不由池上限驱逐，突发峰值与旧版一致，不因本单下降或上升。

### 4.3 与 `LanBackupTransfer` / 阅读页多用例的互相影响

**结论：无别处依赖池子容量 ≥5 的隐含假设；局域网备份链路与 WebView 池零交集。**

- `LanBackupTransfer.kt` 全文件 grep `WebViewPool` 零命中（见 3.3），局域网会话备份/恢复不走 WebView。
- 阅读页与其他前台用例 7 个调用点（3.3 清单）全部是 `acquire` → 用完 `release` 的短生命周期用法，无任何代码假设池内常备 ≥5 个可用实例；全仓容量常量反查仅生产文件两处 + 测试一处文本锁（3.2）。
- `AppConfig.threadCount` 其他读取方（`JsExtensions.kt`、`BookHelp.kt`、`CacheBook.kt`、`Rss.kt`、`BookChapterList.kt`、`BookContent.kt`、`SearchModel.kt`、`CacheBookService.kt`、`CheckSourceService.kt` 等）本单一处未碰，属性语义与取值口径不变。

## 五、自查反例

1. **反例：`threadCount` 实际为 1**。若采用公式方案，`1/10=0`，`min(max(0,1),3)=1`，池子只剩 1 个闲置槽；第二个并发 JS 抓取拿不到缓存，每次新建 + 销毁，闲置复用基本失效。兜底：本单选固定 3，容量不随线程数收缩，线程数 1 时仍留 3 个缓存槽位；反方向 `threadCount=999` 也封顶 3，不会随线程数膨胀到几十槽。
2. **反例：在用数超过 MAX（突发 5+ 个 JS 源并发）**。此时右式为负，归还实例一律销毁，不积压闲置；在用实例不被池上限驱逐，`acquire` 不等待不拒绝。若反推「右式为负是判错」——核对：恒真销毁正是满预算下的期望行为，与旧版 `MAX=5` 在用超 5 时的行为同构。
3. **反例：升级前进程内残留 >3 个闲置实例**。池态不持久化，升级杀进程后新进程池为空；同进程内 MAX 恒定不发生下调；即便出现理论残留，30 秒定时器按 5 分钟（末位 30 分钟）超时清扫，不会泄漏到长期常驻。
4. **反例：判定行加 `coerceAtLeast(0)` 更稳妥？** 复核后否决：语义等价（恒真销毁），无纠错收益；且 `WebViewPoolReleaseContractTest.kt:31` 按源码串 `substringAfter` 定位，改表达式会让既有契约测试锚点漂移。冗余变换不引入。
5. **反例：删除 `AppConfig` import**。复核：`:67 setDarkeningAllowed(AppConfig.isNightTheme)`、`:68 userAgentString = AppConfig.userAgent` 仍在使用，`AppConfig` import 保留；只移除失去用途的 `kotlin.math.max`。

## 六、认知成本

- 本次只改一个私有常量与一行失效 import，未新增概念、未加抽象层；常量注释写明「缓存槽 ≠ 并发额度」的口径，下任接手者不会再误把它当并发上限去调。
- 唯一需要提醒下任：池容量与 `threadCount` 已解耦，若未来要按并发量动态调缓存槽，应另立设计，不要在本常量上恢复 `threadCount/10` 耦合。

## 七、未验证项与交接

- 未本地编译、未跑单测/真机；编译面与运行期真值以云端 CI 为准。
- 交接（发现但未改，按 R57 不动手）：见下节「新发现问题」。

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f
- 逐字引用 1：「只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」（docs/机制-子代理必读.md:10，R57 一条缺陷一单）
- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13，禁 git 写操作）
- 逐字引用 3：「不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14，禁本地编译）
- 逐字引用 4：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35，编数字禁令）
- 逐字引用 5：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15，文件域独占）
- 适用条款：R57 一条缺陷一单（跨模块发现只登记进新发现问题节，未动手改）；禁 git 写操作（未 add/commit/push）；禁本地编译（未跑构建链，仅跑 Python 门禁脚本）；文件域独占（只碰白名单内生产文件 + 本单 docs，未改他人在途改动）；编数字禁令（行号/计数/diff numstat 均实跑回源，内存差值只给定性量级、未编 MB）。

## 新发现问题

1. 旧口径「池大小随 threadCount/10 且下限 5」在仓内注释或历史文档中可能留有表述；本单只改生产代码，docs 与注释残留未扫——**待裁**（另单全仓 grep `threadCount / 10`、`WebView` 池容量表述，核对文档口径）。
2. `BackstageWebView` 后台并发获取 WebView 无在用并发闸，突发大量 JS 源时在用实例数不受池上限约束，内存峰值无上限保护——**已入队**（交总控另单评估是否需要在用并发额度或信号量闸）。
3. `WebViewPoolReleaseContractTest.kt:31` 以源码串 `substringAfter` 锁定 `release` 段落结构，属脆弱文本锁；后续重构 `release` 排版会漂移到测试才暴露——**判废**（结构锁为既有 Q-844 契约口径，本单不扩战场；留待测试加固另单）。
