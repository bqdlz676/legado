# W626 批单 · 缓存补强（预算份额 / 淘汰策略 / 命中统计）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 76 行「缓存」面（旧已入库 98 / 新已入库 4095，本轮无新包），属补强缺口。
- 批号 W626；主题：容量预算份额、LRU / 命中率淘汰、滑动窗口命中统计；全新建，未改 / 未删任何既有文件。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- size（core/src/main/java/io/legado/app/core/cache/budget/size/）：SizeCategory.kt、SizeRow.kt、SizeVerdict.kt、SizeBudgetPlanner.kt
- evict（core/src/main/java/io/legado/app/core/cache/budget/evict/）：EvictPolicy.kt、EvictCandidate.kt、EvictOutcome.kt、EvictionPlanner.kt
- hits（core/src/main/java/io/legado/app/core/cache/budget/hits/）：HitBucket.kt、HitSnapshot.kt、HitVerdict.kt、HitStatTracker.kt
- 测试（core/src/test/java/io/legado/app/core/cache/budget/）：SizeBudgetTest.kt、EvictTest.kt、HitStatTest.kt

## 三、口径与硬约束
- size：按字节上限在多类缓存间切份额；保底下限先行，剩余按权重分配；最大余数法取整补偿，总和严格等于上限；上限 ≤0 全零不除零；下限总和超上限拒绝受理。
- evict：LRU 与命中率优先两档；超水位批量淘汰到目标水位；同刻 / 同率按 key 字典序确定性兜底；留痕计数（条数 / 腾位字节 / 淘汰后占用 / 原因）。
- hits：hit / miss 分别累加；总数 0 命中率返 0.0；滑动窗口分桶保留最近 N 桶；过期剪除只按入参 nowMs 推算，不读系统钟。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；测试只用 org.junit.Test + Assert.*；每包断言 ≥11；规则注释说明为什么。

## 四、自测结论
- 逐件 grep 确认 15 件全部落盘；main 件零第三方 import，仅用 Kotlin stdlib；批内无跨包 io.legado import。
- 断言实调点计数：SizeBudgetTest 22、EvictTest 24、HitStatTest 20，合计 66。
- 禁本地编译：未跑 gradlew/gradle/javac/kotlinc；编译只走云端 CI。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: size.SizeVerdict.Rejected ≡ evict.EvictOutcome.Rejected ≡ hits.HitVerdict.Rejected（拒绝分支嵌套数据类，简单名相同，分属三包；测试仅引用本包 FQN，无跨包 import）。
- DUP-2: 本批 verdict 族 SizeVerdict / EvictOutcome / HitVerdict 互不同名；已避让既有 core.cache.EvictVerdict（淘汰结论件改名 EvictOutcome），无同名碰撞。

## RECEIPT
W626 | 新建 15 | 测试 66 断言 | 判废 0 | 对照组 0

## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节清单；测试断言分布：size 22 / evict 24 / hits 20。
