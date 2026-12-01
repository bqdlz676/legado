# 反思 · GlobePick 类型推断修复（2026-11-30）

1. **做了什么**：基线 HEAD `92d46316`，把 `core/src/main/java/io/legado/app/core/globe/GlobePickContract.kt` 的 `choose()` 两处 `minBy`/`maxBy`（Pair 选择键非 Comparable）改为 `minWith`/`maxWith` + `compareBy`（Float/Int 标量键）；`:112` `minByOrNull` 保留；测试件零改动。

2. **踩的坑 / 教训**：
   - 上一单源码根本没落盘，只贴了编造的 grep 快照。本单验收门槛必须以 `md5sum` 前后对照 + `sed -n` 现场原文为准，不能信报告里的转述。
   - 旧报告残留文档与磁盘事实不符，覆盖前必须先读旧件、以当前磁盘 `sed`/`grep` 为准重写，不沿用其 after 快照与行号。
   - 注释文字里若保留旧算子字面量（`minBy`/`maxBy`），会污染 `grep -c` 计数；措辞要避开被统计的符号串。

3. **我可能判断错的地方**：
   - stdlib `minWith`/`maxWith` 相等元素保留先遍历者的行为，是按公开实现口径推演的，未在本地跑单测证实；并列次序最终由 CI 单测复核。
   - 6 条 CI 报错的逐条编译器文案与 run/job 编号未回云端核对，报告只写了任务书口径。

4. **遗留未决项**：候选坐标 `NaN`/无穷大未在 `pick()` 入口拦截（只拦了触点），已记入报告交接节，待另单评估。

5. **给下任的一句话提醒**：接手本文件先 `md5sum` + `sed -n '136,162p'` 核对磁盘现状；若 CI 仍红，先看 `compareBy` 选择器类型是否被推成 `Comparable<*>`，不要回头把 Pair 键加回来。
