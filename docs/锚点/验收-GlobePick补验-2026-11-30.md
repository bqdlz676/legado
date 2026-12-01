# 锚点卡：验收-GlobePick补验-2026-11-30

- 被验报告：`docs/验收-GlobePick补验-2026-11-30.md`
- 任务基线：仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，HEAD 实测 `0177cb6c0a9e9db3ac84acc36193f1afd47a9b5d`；修红提交 `ae92f9a8ed7ba0973ec27d47edf3bfb9fe381308`。
- 落点文件（唯一被验生产件）：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt`（160 行）
- 被验测试件：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt`（79 行，5 个 `@Test`）
- 关键锚点（当前磁盘行号）：
  - NEAREST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:145`（`minWith`），比较器 `:146`（`compareBy({ distSq(...) }, { it.first })`）
  - TOPMOST 选择处：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:150`（`maxWith`），比较器 `:151`（`compareBy({ it.second.rank }, { it.first })`）
  - 保留未改的 Float 键兜底：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:112`（`minByOrNull`，键为 `Float`，不在报错面）
  - 私有选择函数：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:136`；唯一调用点 `:98`
  - 空候选哨兵：`core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt:58-64`（`GlobePickResult.EMPTY`）；空列表早退 `:89`
  - 测试五用例：`core/src/test/java/io/legado/app/core/globe/GlobePickContractTest.kt:19`（nearest）、`:32`（topmost）、`:46`（同名）、`:59`（降级）、`:72`（空候选）
- 语义口径（冻结，不许改）：NEAREST 距离平方最小、并列取索引靠前；TOPMOST rank 最大、并列取索引靠后。
- 本单判定：七维 6 PASS / 1 FAIL；FAIL 项为 D-1（并列次序无测试锁定，测试件缺陷）；观察项 O-1（未接线）、O-2（候选坐标有限性入口未拦截）。
- 回源要求：报告内结论按全路径 `core/.../File.kt:NN` 回源；修复报告锚点已抽 11 条回源复核一致（见被验报告 §维度 6）。
