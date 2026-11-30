# 锚点卡：修复-CI红-GlobePick类型推断-2026-11-30

> 版本：v2（2026-11-30 本单覆盖上一单残留卡；上一单源码未真实落盘，本卡以当前磁盘事实为准）。

- 被验报告：`docs/修复-CI红-GlobePick类型推断-2026-11-30.md`
- 任务基线：仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，HEAD `92d46316943760023093a09a94592098156260e3`。
- 落点文件（唯一被改生产件）：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
- 关键锚点（改后行号，当前磁盘）：
  - NEAREST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:145`（`minWith`），比较器在 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:146`（`compareBy({ distSq(...) }, { it.first })`）
  - TOPMOST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:150`（`maxWith`），比较器在 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:151`（`compareBy({ it.second.rank }, { it.first })`）
  - 保留未改的 Float 键兜底：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112`（`minByOrNull`，键为 `Float`，不在报错面）
  - 私有选择函数：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:136`；唯一调用点 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:98`
  - 只读核对测试件：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:19` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:32` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:46`
  - 纯度闸：`data_scripts/check-core-purity.py:31`（禁 `android.` / `io.legado.app.ui.` 前缀）
- 语义口径（冻结，不许改）：NEAREST 距离平方最小、并列取索引靠前；TOPMOST rank 最大、并列取索引靠后。
- 回源要求：报告内结论按全路径 `core/.../File.kt:NN` 回源；改后 `grep -c "minBy\|maxBy"` 应仅命中 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull` 一行，裸 `minBy`/`maxBy` 调用为 0。
