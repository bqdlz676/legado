# 反思 · 排查-InkBottomSheet 悬空符号（2026-11-30）

## 1. 做了什么

只读排查 `InkBottomSheet.kt` 的 MM 矛盾态与零命中符号悬空：对照 `git diff` / `git diff --cached` 两侧 hunk、blob 哈希与双向 grep，确认 worktree/HEAD 为 U6 终态、index 为陈旧半成品；总控排查期间 `git reset` 复位主案，本单复核三侧同 blob `83046f32`。另扫 31 个暂存 `.kt` 的 index blob，确认真悬空引用 0 处、陈旧 index 草稿 2 处（1 已闭环、1 待裁）。报告 `docs/排查-InkBottomSheet悬空符号-2026-11-30.md`，锚点 `docs/锚点/排查-InkBottomSheet悬空符号-2026-11-30.md`。未编译、未跑单测，全程零 git 写操作。

## 2. 踩的坑 / 教训

- **静态初版扫描把 SDK 枚举全误判成悬空**：第一版只按「Member 不在自有定义集」判，`Spannable.SPAN_INCLUSIVE_EXCLUSIVE`、`FontFamily.Serif`、`Typeface.SERIF` 等外部接收者全进了候选。绕法：先判 Owner 是否为本仓声明（`object/class/enum class`），非本仓接收者直接归外部跳过；再用 HEAD∪worktree 裸名标识符集做零命中复核。
- **嵌套类型是解析盲区**：`CardState.Hover`、`SheetHostContract.HostState` 这类嵌套声明没被顶层 Owner 表收进，单靠朴素块解析会漏；最终兜底靠裸名全仓 grep 双侧命中确认，而不是硬判缺失。
- **index 才是案发面，worktree 门禁是绿的**：`check-symbol-existence.py` 只读磁盘文件，worktree PASS 不证明 index 干净。这类「暂存旧草稿」必须 `git show :<path>` 取 blob 单独扫，不能信工作区 grep。
- **状态是活的**：排查中途总控完成 reset，前后快照要分开留证；开工时先跑一次 status/diff 存原始输出，处置后再跑一次复核，两段都贴进报告。

## 3. 我可能判断错的地方

- 「并发写手把旧草稿 add 进共享 index」是基于 index mtime（20:49:37）晚于 U6 提交（20:18:02）、且 index/worktree 分叉的推断；git index 不记录 add 者身份，未定位到具体代理或工单，归属可能有误。
- 28 个其余暂存 `.kt`（快照口径 index≠worktree）未逐件比对语义，「多数属在途新工作」是推测；其中可能藏着第二、第三份陈旧草稿，只是本单的文本级扫描没扫出来。
- 扫描为文本级 `Owner.Member` 匹配，不做类型推断；扩展接收者、lambda 接收者、重命名导入下的悬空引用可能漏判，0 真悬空的结论以云端 CI 编译为最终准。

## 4. 遗留未决项

- `ComponentPalette.kt` 陈旧 index 草稿待总控复位；复位后需再跑 `git status` 与 `SHEET_DISMISS_THRESHOLD` 双侧 grep 复核。
- 门禁缺 index blob 扫描通路，已登记入队，待脚本维护方补 `git show :<path>` 核对。
- 28 个待核 `.kt`（快照口径）清单见报告 §5.3 第 3 条，提交前逐件过 `git diff --cached`；并发暂存计数会漂移，以实时 status 为准。
- L2 编译 + 单测真值未取，归云端 CI。

## 5. 给下任的一句话提醒

接手时先 `git diff --cached --name-only` 看暂存面，再对每个可疑文件 `git show :<path>` 看 index 原文——别只看 worktree；见到 `ComponentPalette.旧常量名` 先 `git grep` HEAD 与 worktree 双侧，零命中即悬空，复位用 `git reset HEAD -- <file>`（不动 worktree），别用 `restore --worktree` 覆盖磁盘。
