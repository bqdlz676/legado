# 写码批单 W627 · 书签批处理（批量改色 / 删除 / 搬章）

## 一、缺口与口径
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 表内「书签批处理」面（旧 69 / 新 3974，本轮无新包），属补强缺口。
- 批号 W627：3 子包 × 4 件 main = 12，另 3 件 test，全新建，未改 / 删任何既有文件。
- 口径：改色按选中 id 统一改色，未知 id 留痕，同色跳过不写，结果计数；删除选中项，跨书混选按书分组，越界 id 剔除，空集不崩；搬章随章节号位移，越界钳到最近有效章，同书同章同类书签合并保首条，冲突留痕。

## 二、落盘清单（15 件）
- recolor（4 main）：`core/.../core/bookmark/batch/recolor/` — `RecolorModels.kt`（枚举/快照/明细/汇总/封闭结论）、`RecolorValidator.kt`（空 id/重复/查无/同色归类）、`RecolorPlanner.kt`（稳定排序装配）、`BookmarkRecolor.kt`（门面）。
- remove（4 main）：`core/.../core/bookmark/batch/remove/` — `RemoveModels.kt`、`RemoveValidator.kt`、`RemoveGrouper.kt`（按书归组）、`BookmarkRemove.kt`。
- move（4 main）：`core/.../core/bookmark/batch/move/` — `MoveModels.kt`、`MoveShifter.kt`（位移+钳位）、`MoveMerger.kt`（占槽+合并保首条）、`BookmarkMove.kt`。
- test（3 件）：`core/src/test/java/io/legado/app/core/bookmark/batch/` — `RecolorTest.kt`（26 断言）、`RemoveTest.kt`（28 断言）、`MoveTest.kt`（32 断言）。

## 三、规则自检
- 纯度：main 件无 android / androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟；时间一律 `nowMs: Long` 入参注入。
- 测试：只用 `org.junit.Test` + `Assert.*`；每包断言 ≥11（实计 26 / 28 / 32），按实际调用点计数。
- 确定性：清单按原因权重 → id / bookId → 章节稳定排序；同输入两次逐位一致（有对应用例）。
- 注释：每条规则附简短「为什么 / 适用条件」注释；模型与分支分件，便于单测反例回源。

## 四、边界兜底
- 空选择落封闭空态分支，不崩、不出执行回执；非空全跳过落 AllSkipped（remove）并留痕原因。
- 快照重复 id 只认首次；空白选择 id 用 `sel#N` 定位；章节总数 ≤0 时防御为单章，钳位不出现负章号。
- 冲突判重键为「书 + 目标章」；基线原位书签优先，先到位移书签占槽，后到者合并进冲突清单。

## DUP（同名 / 近名 FQN 隔离）
- `batch.move.RelocatedEntry` ≠ `compute.BookmarkRelocator.Relocated`、`annotate.AnchorRelocator.Relocated`（近名「已迁移」隔离）。
- `batch.move.MergeConflict` ≠ `annotate.BookmarkCluster.Merged`、`compute.ReadingProgressMemo.Merged`（近名「合并」隔离）。
- `batch.remove.BookmarkRemove` ≠ `host.bookmarkmark.BookmarkMarkModel.Remove`（事件名近名隔离）。
- `batch.*.XxxBookmark` 系列 ≠ `host.bookmarkmark.BookmarkMarkModel.Bookmark`（裸名隔离，新件带子包前缀）。
- `batch.move.MoveShifter.Shifted` ≠ `compute.BookmarkRelocator.ChapterTarget`（目标章近名隔离）。

## RECEIPT / CI / OUT
- RECEIPT：W627 | 新建 15 | 测试 86 断言 | 判废 0 | 对照组 0
- CI：禁本地编译（未跑 gradlew / gradle / javac / kotlinc）；待云端 CI 回绿，单测随 CI 跑。
- OUT：15 个源码件 + 本批单；无 APK、无本地构建产物。
