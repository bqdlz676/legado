# 写码-W563-批单-progressguard-20261206

## 1 产出（只新增，未改既有文件）
新包 `core/src/main/java/io/legado/app/core/host/progressguard/`：
- `ProgressGuardModel.kt` 52 行：`ReadingProgress(bookId, chapter, pageInChapter, percent, updatedAtMs)`、`GuardDecision(accept, reason)`、`GuardReason { Ok, Stale, Regress, FutureStamped, NoBook }`。
- `ProgressGuardHost.kt` 95 行：`ProgressGuardHost(nowMs: Long)`；`submit` / `current` / `force` / `snapshot`；时钟由构造器注入，不读系统钟；只读 `stats`，无 IO / 协程 / 日志 / 随机 / 平台类型。
- `ProgressGuardStats.kt` 69 行：`GuardStatsSnapshot(accepted, stale, regress, future)`；`ProgressGuardStats` 含 `bump(decision)` / `snapshot()` / `merge(other)`，KDoc 写明结合律与单位元 `Empty`。
- 测试 `core/src/test/java/io/legado/app/core/host/progressguard/ProgressGuardTest.kt` 207 行，18 条（≥14）；框架仅 org.junit 4，无 kotlin.test。

## 2 判定表（submit 拦截优先级自上而下）
- bookId trim 后为空 → `NoBook` 拒绝，表内记录不动，不入四桶。
- `updatedAtMs > nowMs + 5 分钟`（`FUTURE_TOLERANCE_MS`）→ `FutureStamped` 拒绝；恰在边界上放过。
- 同书已存在且新时刻早于上次 → `Stale` 拒绝，记录保持原样。
- 同书同章同页 → `Ok` 幂等接受，刷新时刻与记录内容。
- 跨章回到更早章节，或同章页退步 ≥2 页 → `Regress` 拒绝；同章回读 1 页在容差内放过。
- 首次落表 / 正常前进 / 容差内回读 → `Ok` 接受落表。
- `force` 绕过守卫直接覆写 / 落表，供恢复场景；空白 bookId 不动作。`snapshot` 出不可变副本。

## 3 未验证项
- 编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc，未跑语法闸。
- 未联网、未改既有文件；测试框架已核为 org.junit 4，未引入内置断言库。
- 已知取舍：跨章回到更早章节一律记 Regress（超出单页回读容差）；若验收要求「章页同时倒退且页退步 >1 才 Regress」，需放宽 `isRegress`。时刻倒退优先于同位置幂等判定，旧时刻不刷新新记录。
- 未接上层：本包为独立守卫状态机，尚无阅读页调用方，接线覆盖率待后续单验证。

## 判重
DUP: 既有 `ReadingProgress` 仅为 `core/health/LibraryHealthScan` 嵌套类（FQN 不同包）；`GuardDecision/GuardReason/ProgressGuardHost/ProgressGuardStats/GuardStatsSnapshot` 全仓 0 命中；HEAD 与 origin/green 均无 `core/host/progressguard/` 路径，判废 0，对照组 0。

RECEIPT: W563 | 新建 4 | 测试 18 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W563-批单-progressguard-20261206.md
