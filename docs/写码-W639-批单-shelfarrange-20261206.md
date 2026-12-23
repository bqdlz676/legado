# 写码批单 W639 · 书架归并排序移动（分组归并 / 四档排序 / 批量移动纯计算）

## 一、缺口与口径
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 表内「书架」面（旧已入库 645 / 新已入库 2380，本轮无新包）。
- 批号 W639：3 子包 × 4 件 main = 12，另 3 件 test，全新建；未改 / 删 `shelf/spine`（W634 已入库），未动任何既有源码。
- 口径：group 同名规范化合并、空组剔除留痕、组内同 id 去重保首条；order 最近阅读 / 书名 / 作者 / 手动序四档，缺失沉底、书名兜底、id 末位兜底；move 跨组移动、缺组懒建、重复移动幂等、三类计数留痕。全部纯 JVM 纯函数，不绘图、不接线。

## 二、落盘清单（15 件）
- group（4 main）：`core/src/main/java/io/legado/app/core/shelf/arrange/group/` — `ArrangeGroupConstants.kt`、`ArrangeGroupBook.kt`、`ArrangeGroupModels.kt`（Trace/Kind/Bucket/Report）、`ArrangeGroupMerger.kt`（归并门面）。
- order（4 main）：`core/src/main/java/io/legado/app/core/shelf/arrange/order/` — `ArrangeOrderConstants.kt`、`ArrangeOrderBook.kt`、`ArrangeOrderModels.kt`（Key/Entry/Report）、`ArrangeOrderSorter.kt`（排序门面）。
- move（4 main）：`core/src/main/java/io/legado/app/core/shelf/arrange/move/` — `ArrangeMoveConstants.kt`、`ArrangeMoveBook.kt`、`ArrangeMoveModels.kt`（Outcome/Trace/Bucket/Report）、`ArrangeMoveMover.kt`（移动门面）。
- test（3 件）：`core/src/test/java/io/legado/app/core/shelf/arrange/` — `GroupTest.kt`（23 断言）、`OrderTest.kt`（21 断言）、`MoveGroupTest.kt`（34 断言）。

## 三、规则自检
- 纯度：main 件无 android / androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟；时间戳由 `nowMs: Long` 入参注入。
- 测试：只用 `org.junit.Test` + `Assert.*`；每包断言 ≥11（实计 23 / 21 / 34），按调用点计数。
- 确定性：同输入两次推演逐位一致（三包各有对应用例）；无随机源、无时间漂移、无 Locale 依赖。
- 注释：每条规则附简短「为什么 / 适用条件」注释；模型与分支分件，便于单测反例回源。

## 四、边界兜底
- 分组：空白 / 全角空格组名规范化后兜底「未分组」；空白 id 不作去重键；播种空组与移空源组壳一律剔除留痕；同名别名每词只记一次痕。
- 排序：缺失时间 ≤ -1、空白标题 / 作者、手动序 MIN_VALUE 均沉底；双方同缺仍按书名 → id 兜底，不产并列抖动；空输入出空报告。
- 移动：目标组空白兜底；请求 id 找不到记 NOT_FOUND 不造空壳；同批重复请求首移走次幂等；目标组仅在真有书移入时懒建，不留空壳。

## DUP（同名 / 近名 FQN 隔离）
- `arrange.group.ArrangeGroupMerger` ≠ `shelf.ShelfGroupPolicy`（状态桶策略 ≠ 自定义分组归并门面；包路径 group 隔离）。
- `arrange.group.ArrangeGroupBucket` ≠ `shelf.model.ShelfGroup`（阅读四态枚举 ≠ 归并后分组壳）≠ `text.sortkey.SortGroup`（排序键分组 ≠ 书架分组）。
- `arrange.order.ArrangeOrderSorter` ≠ `shelf.ShelfOrderPolicy`（外层书架排序策略 ≠ arrange 纯规则门面）≠ `stats.rank.order.RankOrder`（热度名次 ≠ 书架四档排序）。
- `arrange.order.ArrangeOrderKey` ≠ `shelf.ShelfOrderKey`（既有四键枚举 ≠ 本包四档枚举；Arrange 前缀隔离）。
- `arrange.move.ArrangeMoveTrace` / `arrange.group.ArrangeGroupTrace` ≠ `tagboard.*.Trace` / `stats.*Trace`（各域留痕模型，包路径隔离）。
- `arrange.move.ArrangeMoveBucket` ≠ `text.layout.thinout.BucketCell` / `BucketResult`（排版分桶 ≠ 移动后分组壳）。

## RECEIPT / CI / OUT
- RECEIPT：W639 | 新建 15 | 测试 78 断言 | 判废 0 | 对照组 0
- CI：禁本地编译（未跑 gradlew / gradle / javac / kotlinc）；待云端 CI 回绿，单测随 CI 跑。
- OUT：15 个源码件 + 本批单；无 APK、无本地构建产物。
