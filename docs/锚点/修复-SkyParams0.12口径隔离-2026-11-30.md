# 锚点卡 · 修复 SkyParams 0.12f 口径隔离（裁决 B，2026-11-30）

> 用途：本单按裁决 B 对 `SHEET_CLOSE_THRESHOLD_RATIO = 0.12f` 做口径隔离（不改名、不增行、值不动）。逐字引文禁转述；行号以磁盘当前版本为准，回源前须重新 `sed -n` 核落点。
> 基线 HEAD：`c41927da0f90`（`git rev-parse --short=12 HEAD` 实测；共享工作树，开工上一棒 `00a6b55b`）。

## 一、任务三条绝对路径（逐字）

- `/home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/docs/规格-设计-星空天象层-候选A.md`
- `/home/user/Doubao/chats/38454122521460994/legado/docs/审计-SkyParams0.12口径核-2026-11-30.md`

## 二、本单改动落点（实测）

- 定义（未改）：`app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203`
  `const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`
- 注释（本单替换，仍在 `SkyParams.kt:202`，单行 KDoc 未增行）：
  `/** Sheet 关闭阈值，值 0.12f（§五.7）。隔离：与 ComponentPalette.kt:144 SHEET_LOW_OVERSHOOT 数值同为 0.12f 但域不同（星空层 Sheet vs 半屏 Sheet），禁混用；当前零生产消费，仅 SkyContractTest.kt:100 钉值；将来接线须先回规格 §五.7 确认语义（绝对阈值 / 相对余量）。 */`
- 测试消费（未改）：`app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100`
  `assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)`
- 生产消费点：`app/src/main`、`core/src` 零引用（grep 实测仅定义 + 测试钉值 2 处）。

## 三、对照常数落点（未改，仅注释引用）

- 定义：`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144`
  `const val SHEET_LOW_OVERSHOOT: Float = 0.12f`
- 同文件注释：`ComponentPalette.kt:141` `* 低段超调量：fraction < SHEET_DETENT_LOW - SHEET_LOW_OVERSHOOT 视为关闭；`
- 生产消费：`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69`
  `return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||`
- 第三套口径（core，仅对照，不在本单范围）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:93`
  `const val DISMISS_THRESHOLD: Float = 0.15f`

## 四、规格原文落点（实测）

- `docs/规格-设计-星空天象层-候选A.md:190`：「间距与圆角（全部引既有常量，不新造）。」
- `docs/规格-设计-星空天象层-候选A.md:199` 第 25 条：
  `25. Sheet 三段高度 30% / 60% / 90%（SHEET_DETENT_LOW/MID/HIGH），关闭阈值 0.12（SHEET_LOW_OVERSHOOT）。`
- 规格全文 grep `SHEET_CLOSE_THRESHOLD_RATIO`：零命中；规格未写该 0.12 的判定式形式（绝对阈值 / 相对余量）。

## 五、判读结论

- 规格 `:199` 挂名 `SHEET_LOW_OVERSHOOT` 系引用 ComponentPalette 既有常量名（段首 :190「引既有常量，不新造」），未给星空层单独登记符号 → 裁决 B 分支 B1：**不改名，只加隔离注释**。
- 未触发止损删除：规格挂名 ≠ 公式认定，语义口径证据缺口仍在；是否删 / 委托交总控复核，本单未自行删除。

## 六、漂移与门禁实测

- 行数 `272 = 272`（零行漂移）；字节 `13164 → 13455`（+291，仅注释增量）；`git diff --numstat` 本单文件 `1  1`（同行替换）。
- `grep -rn "SkyParams.kt:" docs/ | wc -l`：改前 `82`；改后全仓 `92`（本单三份新文档自身新增 10 处），排除本单新文档后旧文档仍 `82`，行号零漂移。
- `python3 data_scripts/kotlin-syntax-lint.py`（本单两文件）：`KOTLIN-LINT: PASS（2 个文件）` rc=0。
- `check-symbol-existence.py` 限定本单两文件：`NODEF 0 / ARITY 0 / PACKAGE 0, files 2 calls 228` rc=0。
- 全仓 `--changed` 口径 4 处 PACKAGE 均为他棒在途文件，非本单引入。

## 七、回源命令

```
sed -n '195,203p' docs/规格-设计-星空天象层-候选A.md
sed -n '190,215p' app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt
grep -rn "SHEET_CLOSE_THRESHOLD_RATIO" --include=*.kt .
git diff --stat -- app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt
```
