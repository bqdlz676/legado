# W663 批单 · 同步迁移（fieldmap 字段映射 / losscheck 损失检测 / rollback 分步回退）

## 一、缺口出处
- 总账：docs/清点-功能面总账-20261207复算.md 第 74 行「云同步」面（26/2424）、第 50 行「设置」面（48/2748），均属补强缺口。
- 批号 W663；主题：旧→新字段映射与同义优先序、迁移前损失检测与不可迁移报告、分步逆操作栈与只读锁定；全新建，未改 / 未删任何既有文件。

## 二、落盘清单（3 子包 × 4 件 main = 12，测试 3 件）
- fieldmap（core/src/main/java/io/legado/app/core/syncmigrate/fieldmap/）：FieldMapEntry.kt、FieldMapTable.kt、SynonymPriority.kt、FieldMapper.kt
- losscheck（core/src/main/java/io/legado/app/core/syncmigrate/losscheck/）：FieldKind.kt、FieldSpec.kt、LossIssue.kt、LossChecker.kt
- rollback（core/src/main/java/io/legado/app/core/syncmigrate/rollback/）：RollbackStep.kt、RollbackStack.kt、RollbackResult.kt、RollbackMachine.kt
- 测试（core/src/test/java/io/legado/app/core/syncmigrate/）：FieldMapTest.kt、LossCheckTest.kt、RollbackTest.kt

## 三、口径与硬约束
- fieldmap：旧主字段→新字段；同义词按声明序候补，首个非 null 命中；显式 null 视同缺席；未收录字段原样保留不丢；命中与保留分表留痕。
- losscheck：缺键与 null 同判必填缺失；在场类型不符记 TypeMismatch；按分组分开计缺失/不符；硬伤字段进 nonMigratable；可选缺席不阻断。
- rollback：栈顶向栈底逆退；失败步停在最近一致点出部分回退；不可逆步前缀逆退后锁只读；空栈出 Failed；时间一律 nowMs: Long 入参。
- 纯 JVM：禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；测试只用 org.junit.Test + Assert.*；每包断言 ≥11；规则注释说明为什么。

## 四、自测结论
- 逐件 find/grep 确认 15 件全部落盘；main 件零 import，仅用 Kotlin stdlib。
- 断言实调点计数（扣 import 行）：FieldMapTest 37、LossCheckTest 46、RollbackTest 38，合计 121。
- 禁本地编译：未跑 gradlew/gradle/javac/kotlinc；编译只走云端 CI。

## DUP（同名 / 近名符号 FQN 隔离，禁跨包互相引用）
- DUP-1: core.syncmigrate.fieldmap.FieldMapEntry ≡ core.settingsdeepen.migrate.MigrationEntry（旧→新映射条目）。
- DUP-2: core.syncmigrate.fieldmap.FieldMapTable ≡ core.settingsdeepen.migrate.MigrationMap（旧→新只读索引表）。
- DUP-3: core.syncmigrate.fieldmap.FieldMapper.MapTrace ≡ core.syncdeepen.retry.RetryTrace ≡ core.syncdeepen.window.WindowTrace ≡ core.sync.delta.changeset.ChangeNote（留痕）。
- DUP-4: core.syncmigrate.losscheck.LossIssue ≡ core.syncdeepen.summary.DiffEntry（差异/问题条目）。
- DUP-5: core.syncmigrate.losscheck.LossChecker.GroupCount ≡ core.syncdeepen.summary.DiffCounts（分组计数）。
- DUP-6: core.syncmigrate.rollback.RollbackOutcome ≡ core.sync.delta.resume.ResumeResult ≡ core.sync.delta.clock.ClockResult（结论封闭族）。
- DUP-7: core.syncmigrate.rollback.RollbackMachine ≡ core.sync.delta.resume.ResumeMachine（分步状态机）。

## RECEIPT
W663 | 新建 15 | 测试 121 断言 | 判废 0 | 对照组 0

## CI
未触发：按规矩禁本地编译，云端 CI 待调度层触发；本批不占编译槽。

## OUT
- main 12 件 + test 3 件绝对路径见第二节；测试断言分布：fieldmap 37 / losscheck 46 / rollback 38。
