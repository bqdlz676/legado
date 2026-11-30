# 锚点卡：docs/锚点/修复-CI红-GlobePick类型推断-2026-11-30.md

> 版本：v2（2026-11-30 本单覆盖上一单残留卡；上一单源码未真实落盘，本卡以当前磁盘事实为准）。

- 被验报告：`docs/修复-CI红-GlobePick类型推断-2026-11-30.md`
- 任务基线：仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`；改前基线 HEAD `92d46316943760023093a09a94592098156260e3`，当前仓 HEAD `0177cb6c`。
- 落点文件（唯一被改生产件）：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`
- 在册单号：Q-698（`docs/派单台账.md:723`）。

## E1 问题（任务与根因）

- 任务首行：把 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt` 的两处 `minBy`/`maxBy` 改为类型可推断写法，真正落盘并自证。
- 根因：`minBy`/`maxBy` 的选择键必须是 `Comparable`；原写法把 `distSq(...) to index`（`Pair<Float, Int>`）与 `c.rank to index`（`Pair<Int, Int>`）当选择键，`kotlin.Pair` 未实现 `Comparable`，类型参数 R 推不出上界、返回值又不满足 `Comparable<R>`，CI 报类型推断 / 返回类型不匹配错误，全集中在 `choose()` 两处。
- 范围限定：只改 `choose()` 内 NEAREST 与 TOPMOST 两处选择逻辑；语义严禁改变；`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull`（键为 `Float`，不在报错面）按需保留；测试件只读核对。

## E2 证据（文件:行 回源锚点，当前磁盘实测）

- NEAREST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:145`（`minWith`），比较器在 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:146`（`compareBy({ distSq(...) }, { it.first })`）。
- TOPMOST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:150`（`maxWith`），比较器在 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:151`（`compareBy({ it.second.rank }, { it.first })`）。
- 保留未改的 Float 键兜底：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112`（`minByOrNull`，键为 `Float`，不在报错面）。
- 私有选择函数：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:136`；唯一调用点 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:98`。
- 只读核对测试件：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:19` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:32` / `core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:46`。
- 纯度闸：`data_scripts/check-core-purity.py:31`（禁 `android.` / `io.legado.app.ui.` 前缀）。
- 命令证据：`grep -n "minBy\|maxBy\|minWith\|maxWith" core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`；`grep -c "minBy\|maxBy" core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt` 计数为 1，唯一命中 `:112` 的 `minByOrNull`，裸 `minBy {` / `maxBy {` 选择器写法清零。

## E3 结论（本轮实际结果标记）

- E3 结果：PASS。`choose()` 两处选择算子类型推断已修——`minBy`/`maxBy` 改为 `minWith`/`maxWith` + `compareBy` 两级选择键，键均为 `Float` / `Int` 标量（Comparable），不再把 `Pair` 当选择键。
- 落盘指纹：文件 md5 改前 `52eaaa1076730bdcc99a691f76ba252e` → 改后 `f133cbd890ebac1a298346ec5a3279db`（当前磁盘实跑 `md5sum` 复核一致）。
- 语义保持：NEAREST 距离平方最小、并列取索引靠前；TOPMOST rank 最大、并列取索引靠后；两级选择器主键 + 次序键方向与旧元组字典序一一对应，未反转。
- 未验证项：本地未编译、未跑单测；编译与单测真值待云端 CI。候选坐标 NaN / 无穷大入口未拦截，已在报告交接节登记另单评估。

- 语义口径（冻结，不许改）：NEAREST 距离平方最小、并列取索引靠前；TOPMOST rank 最大、并列取索引靠后。
- 回源要求：报告内结论按全路径 `core/.../File.kt:NN` 回源；改后 `grep -c "minBy\|maxBy"` 应仅命中 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112` 的 `minByOrNull` 一行，裸 `minBy`/`maxBy` 调用为 0。
