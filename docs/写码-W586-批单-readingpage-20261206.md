# 写码 W586 · 批单 reading/page 三包：pos / progress / jump

## §1 范围与落地
- 单号 W586；落地 2026-12-07；仓库根 `legado/`；仅新建 `core/.../reading/page/{pos,progress,jump}/`，未删改任何既有件。
- 口径核对既有 4 件：`reading/model/ReadingPosition`、`reading/position/ReadPosition`、`text/layout/paginate/PaginationStats`、`text/layout/progress/ProgressPoint`；下标 0 起始、越界 coerceIn 夹取、空拓扑回落不除零。
- core 纯 JVM：时间入参 `nowMs:Long`，不读系统时钟；测试只用 `org.junit.Test` + `org.junit.Assert.*`。

## §2 三包契约
- `pos/`：`ReadAnchor(bookId,chapterIndex,charIndex,pageIndex)` 四字段齐备才 `isValid`；`AnchorCodec` 串形 `v1:<bookId>:<chapter>:<char>:<page>`，null/空白/段不足/非数字/版本不符回落 `invalid()` 不抛异常；`AnchorCompare` 序 书→章→char→page；`AnchorRepair` 夹末章/章尾/末页、未知置 0，逐条写 traces。
- `progress/`：`PageProgress(currentPage,totalPages,firstCharIndex)` 构造夹取；`ProgressMath` total≤0 返 0、total==1 返 100%、remaining=`max(0,total-1-current)`、pageForPercent 夹 0..total-1；`ProgressPersist` v1 快照非法串走默认；`ProgressMigrate` 旧版补缺省、越界夹取、升版本号。
- `jump/`：`JumpTarget` 密封四型 ChapterStart/ChapterEnd/ByPercent/Bookmark；`JumpResolver` 越界夹取、空目录回落 `(0,0)`；`JumpHistory` 容量入参、相邻重复不入栈、超限丢最旧、新锚清空前进栈；`JumpGuard` nowMs 入参、忙时与静默期拒绝、endJump 释放。

## §3 测试清单
- `pos/AnchorTest.kt`：35 断言；非法锚回落（null/空白/段不足/非数字/版本不符）、跨章比较、同章 char→page 定序、bookId 优先、修复夹末章/章尾/末页/置 0/空目录。
- `progress/ProgressTest.kt`：32 断言；除零返 0、单页 100%、剩余页不为负、页号反查夹取、快照往返与非法回落、v0/裸二整数迁移升级、越界夹取、垃圾串回落。
- `jump/JumpTest.kt`：27 断言；章首/章末/百分比越界夹取、空目录回落、书签锚修复、历史往返、相邻去重、容量上限丢最旧、新锚清前进栈、守卫并发拒绝/静默期/释放。

## §4 边界与未验证
- 空目录、空章、零页、负下标、超容量、静默期贴边、无前缀旧形、垃圾串均有显式口径；不留空白态与崩溃路径。
- 未本地编译（禁 gradlew/gradle/javac/kotlinc）；单测未 JVM 实跑，编译与结果待云端 CI。
- 未接上层阅读页 / 目录真实流量；锚点 bookId 口径不含冒号，与既有身份键约束一致。

DUP: 与 reading/position、reading/model、text/layout/paginate、text/layout/progress 既有实现并存对照，不删不改不判废。
RECEIPT: W586 | 新建 12 main + 3 test | 断言 94（35/32/27）| 判废 0
HEAD: 未 commit/push/add（按单禁操作）
state: 待 CI 编译与单测
