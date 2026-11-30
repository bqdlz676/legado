# 锚点卡 · 审计 SkyParams 0.12f 口径核（Q-740，2026-11-30）

> 用途：本单只核不改，核对 `SHEET_CLOSE_THRESHOLD_RATIO = 0.12f` 是否与 `SHEET_LOW_OVERSHOOT` 同源。逐字引文禁转述；行号以磁盘当前版本为准，回源前须重新 `sed -n` 核落点。
> 基线 HEAD：`3b476e05`（`git log --oneline -3` 实测）。

## 一、任务三条绝对路径（逐字）

- `/home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt`
- `/home/user/Doubao/chats/38454122521460994/legado/docs/规格-设计-星空天象层-候选A.md`
- `/home/user/Doubao/chats/38454122521460994/legado/app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt`

## 二、待核常数落点（实测）

- 定义：`app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:203`
  `const val SHEET_CLOSE_THRESHOLD_RATIO: Float = 0.12f`
- 同文件注释：`SkyParams.kt:202` `/** Sheet 关闭阈值 0.12（§五.7）。 */`
- 测试消费：`app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100`
  `assertEquals(0.12f, SkyParams.SHEET_CLOSE_THRESHOLD_RATIO, 1e-6f)`
- 测试同处注释：`SkyContractTest.kt:91` `// §五.6/7：标签距 8dp、热区 48dp、Sheet 圆角 20dp、印框 2dp、列表 8dp、三段 30/60/90%、阈值 0.12。`
- 生产消费点：`app/src/main`、`core/src`、`modules` 零命中（grep 实测 rc=1 于 core/modules）。

## 三、对照常数落点（实测）

- 定义：`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:144`
  `const val SHEET_LOW_OVERSHOOT: Float = 0.12f`
- 同文件注释：`ComponentPalette.kt:141` `* 低段超调量：fraction < SHEET_DETENT_LOW - SHEET_LOW_OVERSHOOT 视为关闭；`
- 生产消费：`app/src/main/java/io/legado/app/ui/components/InkBottomSheet.kt:69`
  `return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||`
- 第三套口径（core，仅对照，不在本单范围）：`core/src/main/java/io/legado/app/core/host/SheetHostContract.kt:93`
  `const val DISMISS_THRESHOLD: Float = 0.15f`

## 四、规格原文落点（实测）

- `docs/规格-设计-星空天象层-候选A.md:199` 第 25 条：
  `25. Sheet 三段高度 30% / 60% / 90%（SHEET_DETENT_LOW/MID/HIGH），关闭阈值 0.12（SHEET_LOW_OVERSHOOT）。`
- 规格全文 grep `SHEET_CLOSE_THRESHOLD_RATIO`：零命中。
- 规格未写该 0.12 的判定式形式（绝对阈值 / 相对低段锚点余量），未写公式。

## 五、星空层 Sheet 现状（实测）

- `app/src/main/java/io/legado/app/ui/map/globe/astro/ui/SkySheet.kt:192` `onDismiss: () -> Unit`
- `SkySheet.kt:266` `.clickable(onClick = onDismiss)`
- `SkySheet.kt` 内无 `fraction` / 拖拽阈值判定式（grep `0.12|dismiss|close|overshoot|threshold|fraction` 仅命中 onDismiss 回调名）。
