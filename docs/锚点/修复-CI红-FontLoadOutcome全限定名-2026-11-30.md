# 锚点卡：修复-CI红-FontLoadOutcome全限定名-2026-11-30

- 被验报告：`docs/修复-CI红-FontLoadOutcome全限定名-2026-11-30.md`
- 任务基线：仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，HEAD `0177cb6c0a9e9db3ac84acc36193f1afd47a9b5d`。
- 落点文件（唯一被改生产件）：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt`
- 关键锚点（改后行号，当前磁盘）：
  - 体积不可读分支：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:75`（`FontLoadOutcome.LoadFailed.SizeUnreadable`）
  - 字节不可读分支：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:88`（`FontLoadOutcome.LoadFailed.BytesUnreadable`）
  - 构造失败分支：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:91`（`FontLoadOutcome.LoadFailed.HandleConstructionFailed`）
  - 一级分型保留未改：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:79`（`RejectedOversize`）、`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:93`（`Ready`）
  - 定义侧：顶层 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:108`（`sealed interface FontLoadOutcome`）；二级 `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:129`（`sealed interface LoadFailed`）；三 data class `core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:132` / `:135` / `:138`
  - 口径注释：`core/src/main/java/io/legado/app/core/port/FontLoadPolicy.kt:20-26`（〔写法口径·勿回退〕，对齐 `core/src/main/java/io/legado/app/core/host/ReadingHost.kt` 末尾注释）
  - 只读核对测试件：`core/src/test/java/io/legado/app/core/port/FontLoadPolicyTest.kt:74` / `:91` / `:108`（断言早已全限定，零改动）
- 语义口径（冻结，不许改）：评估顺序 体积 → 预算红线 → 字节 → 构造缝；任一步失败落对应失败分型，不再以 null 吞掉；预算 `size > budget` 才拒，等于上限通过。
- 回源要求：报告内结论按全路径 `core/.../File.kt:NN` 回源；`grep -rn "FontLoadOutcome\.\(SizeUnreadable\|BytesUnreadable\|HandleConstructionFailed\)" core/` 必须无输出（rc=1），旧两层写法清零。
