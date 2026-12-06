# 写码 W645 · 批单 settingsdeepen 三包：deps / reset / migrate

## §1 范围与落地
- 单号 W645；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../settingsdeepen/{deps,reset,migrate}/` 与 3 件 test，未删改既有件。
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 设置面（旧 48 / 新 2748，本轮已落 settings/items，此为二次深化）；`core/settings/items` 只读复用，未改。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统时钟；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/线程；测试只用 `org.junit.Test` + `org.junit.Assert.*`。

## §2 三包契约
- `deps/`：`DepsNode(key,category,directChildren)` 空白拒绝；`DepsEdge(parent,child)` 禁自环；`DepsGraph.build` 驳回节点重名 / 端点未知 / 边重复，原因全量列清单；`DepsTopology` Kahn 入度剥壳，同层按键名升序稳定序，成环回带环路径与原因；`DepsCascade.disableDownstream` BFS 传递下游闭包，区分新禁与本已禁，`applyToEnabled` 只翻闭包内键。
- `reset/`：`ResetScope` ALL/CATEGORY；`ResetRequest(scope,category,whitelist,explicitKeys)` CATEGORY 校验分类名；`ResetTrace` 三类 ResetToDefault/KeptWhitelist/UnknownKeySkipped；`ResetCounters` 按分类归集 + 总数 + 时间戳，缺归类入 uncategorized；`ResetEngine` 先 plan 后 apply，白名单保留、未知键跳过不捏造、落地调 `SettingItem.reset()` 回默认。
- `migrate/`：`MigrationEntry(oldKey,newKey)` 禁空白禁相等；`MigrationMap` 旧键重复构造期拒绝；`MigrationBackfill` 仅补缺键、已有新键不覆盖；`MigrationConflict` 新旧并存新值优先旧值留痕 KeptNew，仅旧值接管 TakenOver，双侧无值空结论；`MigrationEngine` 回填→冲突→合并三步，版本号 / 时间戳非负校验。

## §3 测试清单
- `settingsdeepen/DepsTest.kt`：34 断言；构造拒绝、建图通过与三类驳回、拓扑父先于子与稳定序、成环路径、图未建成驳回、未知根、级联闭包与落地翻转。
- `settingsdeepen/ResetTest.kt`：39 断言；口径校验、全量 / 分类 / 显式选键、白名单保留、未知键跳过、分类计数与未归类桶、留痕三类、不改原表、空表零计数。
- `settingsdeepen/MigrateTest.kt`：36 断言；条目 / 映射表校验、查表命中与未收录、回填补缺与不覆盖、旧值缺失、冲突 KeptNew/TakenOver/空结论、编排合并留痕、负版本负时间戳拒绝、空回执。

## §4 边界与未验证
- 空键、重名、自环、成环、未知端点 / 根键 / 显式键、白名单、缺分类、新旧并存、双侧无值、空表空映射均有显式口径；无空白态与崩溃路径。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。
- 未接上层设置页 / 真实存储流量；分类映射、白名单、旧新键清单由接线层传入，本层不维护。

DUP: 与 `settings/SettingDependencyResolver`、`settings/SettingsMigrationArbiter`、`settings/store/SettingsMigrator`、`settings/sync/ConflictResolver`、`settings/items/rule/SettingDepend`、`settings/items/store/SettingMigrate` 并存对照，不删不改不判废；嵌套同名 `Outcome`（DepsTopology / DepsCascade）、`Report`（MigrationBackfill / MigrationEngine）按 FQN 隔离，测试 import 到子包级。
RECEIPT: W645 | 新建 15 | 测试 109 断言（34/39/36）| 判废 0 | 对照组 0
CI: 待云端 CI 编译与单测；本单未 commit/push/add。
OUT: 12 main + 3 test 落 `core/src/main|test/java/io/legado/app/core/settingsdeepen/`。
