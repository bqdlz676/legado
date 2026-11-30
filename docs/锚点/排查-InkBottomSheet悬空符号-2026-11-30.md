# 锚点卡 · 排查-InkBottomSheet 悬空符号（2026-11-30）

> 用途：本卡定位主案 `InkBottomSheet.kt` 的 MM 矛盾态、U6 终态出处与同类扫描口径；逐字引文禁转述，复核命令照抄。配套报告：`docs/排查-InkBottomSheet悬空符号-2026-11-30.md`。

## 一、逐字引文（文件:行）

- `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69`：`return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||`
- `app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:70`：`(fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)`
- `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144`：`const val SHEET_LOW_OVERSHOOT: Float = 0.12f`
- `core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:96`：`const val DISMISS_VELOCITY_PX_PER_SEC: Float = 600f`
- `docs/修复-Sheet关闭判定式收口-2026-11-30.md:45`：「`SHEET_DISMISS_THRESHOLD` 全仓零命中……该矛盾暂存态属另一单/U6 链路遗留，按文件域独占规矩本单不删、不改、不复位。」

## 二、定位（blob 对照）

- HEAD = worktree = blob `83046f32`（U6 终态：新名 + 契约速度常量 + `SheetHostContract` import，`InkBottomSheet.kt:38`）。
- 处置前 index = blob `850b18fd`（陈旧半成品：旧名 `SHEET_DISMISS_THRESHOLD` + 硬编码 `600f`，无 import；对象库留存，`git cat-file -t 850b18fd` = `blob`）。
- 退役符号 `SHEET_DISMISS_THRESHOLD`：HEAD grep 零命中、worktree grep 零命中（exit=1）。

## 三、处置与复核命令（只读复核；复位由总控执行）

```
git status --porcelain -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
git diff -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
git diff --cached -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
git ls-files -s app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt
```

- 已处置动作（总控）：`git reset -q HEAD -- app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt`——只复位 index，不动 worktree。
- 复核判据：三条命令输出全空，`ls-files` blob 为 `83046f3262174b12df14bf62005f7cd2ca5ff1b4`。

## 四、同类扫描口径（报告 §五）

- 暂存 `.kt`：`git diff --cached --name-only -- '*.kt'`；逐 blob `git show :<path>` 取 index 内容。
- 基线：HEAD∪worktree 标识符集；`Owner.Member` 裸名双侧零命中才记真悬空。
- 实测：暂存 `.kt` 31；index≠worktree 29；index 内退役符号命中 1（`ComponentPalette.kt`）；真悬空 0。

## 五、待裁项（交总控，本单不动手）

- `ComponentPalette.kt` 陈旧 index 草稿：建议总控核对后 `git reset HEAD -- app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt`；复核行 `:134`、`:144`。
- 28 个其余暂存 `.kt`（快照口径 index≠worktree）：提交前逐件 `git diff --cached -- <file>` 核对语义；计数以提交前实时 `git status` 为准。
