# 写码 W719 批单 — 阅读会话恢复（sessionrestore）

## 一、范围
纯 JVM Kotlin，仅新增不改既有；子包 state/restore/conflict 各 4 生产件，测试 3 个。

## 二、硬约束
- 禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统时钟；时间一律 nowMs:Long 入参。
- 序列化纯字符串手工拼接；测试仅 org.junit.Test + org.junit.Assert.*；每条规则一行注释。
- 禁 gradlew/gradle/javac/kotlinc；禁 git 命令。

## 三、文件清单
- state: ReadingSession.kt / SessionCodec.kt / SessionClock.kt / SessionSanitize.kt
- restore: RestoreTarget.kt / RestorePlanner.kt / RestoreGuard.kt / RestoreFallback.kt
- conflict: SessionConflict.kt / ConflictResolver.kt / ConflictReport.kt / ConflictQuota.kt
- 测试: SessionCodecTest.kt / RestorePlannerTest.kt / ConflictResolverTest.kt，各 ≥11 断言。

## 四、验收标准
- 编码格式与解码成功；缺字段/非法数字回 null；stale 回拨归 0；sanitize 负项归零、空设备兜底 unknown。
- 章节缺失取最近存在章、无候选取 0 章；偏移夹章末；reason 三态；valid 判定；FRESH 兜底。
- 新者胜、平手按设备字典序；三态 reason；描述格式；配额按 winner.updatedAtMs 降序，max<=0 不裁。

## DUP
与既有 legado 排版层无复用、无同名导出；全新独立包，不改动旧格式兼容层。

## RECEIPT
落盘 core/src/main/java/io/legado/app/core/sessionrestore/ 与 core/src/test/java/io/legado/app/core/sessionrestore/。

## CI
不在沙箱编译；编译仅走云端 CI，本地不跑 gradle/javac/kotlinc。

## OUT
交付 12 生产件 + 3 测试 + 本批单；验收以测试断言与规格逐条对照为准。
