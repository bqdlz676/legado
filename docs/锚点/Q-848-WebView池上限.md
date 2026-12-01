# 锚点卡 · Q-848 WebView 池上限收敛到 3（D23 架构优化子项：只动池化，不动业务语义）

> 任务来源：`docs/排期-功能先行清单-2026-11-30.md` 第二节第 2 条「D23 架构优化子项：WebView 池 max3」，边界写明「只动池化与 bench，不动业务语义」。
> 文件域：仅 `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 一个生产文件；本卡与 `docs/修复-Q-848-WebView池上限.md`。
> 红线：不动 `acquire` / `release` 公开签名；不动 `lastUseTime`、`IDLE_TIME_OUT*`、`delay(30_000)`、`clock.nowMillis()`；不改 `AppConfig.threadCount` 语义与其他读取方；不新增无人读的开关；不 import internal；不内联 8 位十六进制；单文件 ≤600 行；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt:38`（改后）：`private const val CACHED_WEB_VIEW_MAX_NUM = 3`；池子总容量（闲置+使用）固定 3，旧下限 5 不再保留。
- `app/src/main/java/io/legado/app/help/webView/WebViewPool.kt:109`（逐字未改）：`if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size) {`；回收判定表达式原样保留，契约测试 `WebViewPoolReleaseContractTest.kt:31` 的源码串锚点不失效。
- `app/src/main/java/io/legado/app/help/config/AppConfig.kt:422`：`get() = appCtx.getPrefInt(PreferKey.threadCount, 32)`；`threadCount` 默认 32，本单不修改其语义。
- `app/src/main/java/io/legado/app/ui/config/sections/OtherSection.kt:194`：`NumberTarget(R.string.threads_num_title, 1, 999, AppConfig.threadCount)`；线程数用户可调区间 1..999。
- `app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:154`：`val pooledWebView = WebViewPool.acquire(appCtx, forBackground = true)`；后台 JS 抓取唯一池获取点。
- `app/src/main/java/io/legado/app/help/http/BackstageWebView.kt:185`：`released?.let { WebViewPool.release(it) }`；后台实例归还池唯一出口。

## 二、机械判据（≥5，全部可被 grep / 实跑命中）

1. **常量值为 3 且无下限 5 残留**：`grep -n "CACHED_WEB_VIEW_MAX_NUM" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 命中 `:38 private const val CACHED_WEB_VIEW_MAX_NUM = 3` 与 `:109` 判定行；`grep -n "threadCount / 10\|, 5)" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 零命中（旧公式与下限 5 清零）。
2. **失效 import 已清**：`grep -n "kotlin.math.max" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 零命中；`python3 data_scripts/check-ext-imports.py` PASS（rc=0）。
3. **回收判定行逐字未改**：`grep -n "idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 命中 `:109`，与改前源码串一致；契约测试 `app/src/test/java/io/legado/app/help/webView/WebViewPoolReleaseContractTest.kt:31` 仍以该串为 `substringAfter` 锚点。
4. **公开签名零改动**：`grep -n "fun acquire\|fun release" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 命中 `:50 fun acquire(context: Context, forBackground: Boolean = false)` 与 `:77 fun release(pooledWebView: PooledWebView)`，签名与改前一致。
5. **时钟/超时常量零改动**：`grep -n "clock.nowMillis\|IDLE_TIME_OUT\|delay(30_000)\|lastUseTime" app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` 命中行号与改前一致（`:133` 入池时刻、`:150` id 毫秒段、`:179` 清理基准、`:39/:40` 超时常量、`:177` 30 秒周期）。
6. **无跨文件容量假设**：`grep -rn "CACHED_WEB_VIEW_MAX_NUM" app/src` 仅命中生产文件两处 + 契约测试一处文本锁；`grep -n "WebViewPool" app/src/main/java/io/legado/app/help/storage/LanBackupTransfer.kt` 零命中（局域网备份不走 WebView 池）。
7. **文件规模**：`wc -l app/src/main/java/io/legado/app/help/webView/WebViewPool.kt` = 214 行 ≤600；`python3 data_scripts/kotlin-syntax-lint.py <该文件>` PASS（rc=0）。

## 三、口径与取舍

- **固定 3，不做配置驱动**：池只承担闲置实例复用缓存，不是并发额度——在用实例由 `acquire` 按需新建、不受 MAX 约束。容量与 `threadCount` 解耦，避免低线程数下缓存槽被压到 1 造成频繁新建/销毁；不新增可配置项，杜绝孤儿开关。
- **判定行不加 `coerceAtLeast(0)`**：`inUsePool.size >= MAX` 时右式为 0 或负数，`idlePool.size` 恒非负，比较恒真即「一律销毁」，正是期望行为；Int 比较负数不报错，clamp 与现状语义等价、属冗余变换，且会破坏既有测试的逐字串锚点，故不加。
- **不做启动期超额裁剪**：池态纯内存、不持久化，升级杀进程后新进程 `idlePool` 为空；单进程内 MAX 初始化后恒定，不存在会话内从 5 降到 3 的溢出；归还满即销毁 + 30 秒超时定时器两条既有通路自然回收。
- **内存口径**：只做定性推演，不编 MB 数字；单实例常驻内存量级以真机 Profiler 实测为准。

## 四、兜底边界

- **突发并发超过 3 个 JS 源**：在用实例不被池上限驱逐，`acquire` 不等待不拒绝；超出部分归还时直接销毁，不积压闲置。
- **`threadCount` 调到 1**：固定 3 不随线程数收缩，仍留 3 个闲置槽，不出现单槽抖动；调到 999 也封顶 3，不随线程数失控膨胀。
- **进程内遗留 >3 闲置实例**：仅理论上存在于跨版本热加载场景；本仓 APK 升级即杀进程，实际不可达；超时定时器 5 分钟（末位 30 分钟）兜底清扫。
- **契约文本锁脆弱性**：测试以源码串定位释放路径，后续若重构 `release` 段落需同步改测试；本单不扩战场，登记入报告「新发现问题」。
