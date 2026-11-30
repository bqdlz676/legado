# 锚点卡 · core 无测试件补测 TextNormalizer 与 ShelfState（2026-11-30）

> 用途：本单两个测试文件的前置锚点。逐字引文禁转述；断言表达式与工厂字段值一个字不许动。
> 必读件 `docs/机制-子代理必读.md` sha256 前 12 位：`393f2d9f249f`。

## 一、逐字引文（文件:行）

- `core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt:20-21`：「override fun normalize(raw: String): String =」「raw.trim().replace(Regex("\\s+"), " ")」
- `core/src/main/java/io/legado/app/core/shelf/ShelfState.kt:90`：「fun initial(): ShelfState = ShelfState(」
- `core/src/main/java/io/legado/app/core/shelf/ShelfState.kt:106`：「fun emptyGuided(」
- `docs/审计-core测试覆盖盘点-2026-11-30.md:106`：「| 5 | core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt | 22 | 无 | — | 0 | 0 | 完全无测试（§4-1） |」
- `docs/审计-core测试覆盖盘点-2026-11-30.md:123`：「| 22 | core/src/main/java/io/legado/app/core/shelf/ShelfState.kt | 119 | 无专属；ShelfReducerTest 间接触达 emptyGuided | — | 0 | 0 | 工厂与生命周期枚举无直接断言（§4-6） |」

## 二、实际能力锚点（从源码读出，禁假设）

### TextNormalizer（22 行，接口 + 默认实现）

- `:12` 接口方法 `fun normalize(raw: String): String`。
- `:19` `class DefaultTextNormalizer : TextNormalizer`。
- `:20-21` 唯一实现体：`raw.trim().replace(Regex("\\s+"), " ")`。
- 能力仅两条：首尾空白剥除；连续空白折叠为单个半角空格。不做全角半角 / 标点 / Unicode 归一。

### ShelfState（119 行，枚举 ×2 + 锚点 + 快照 + 两工厂）

- `:12` `enum class ShelfLifecycle`：CONTENT / INIT_LOADING / REFRESHING / EMPTY / ERROR / DISABLED / OFFLINE（七态）。
- `:42` `data class ShelfAnchor(val index: Int, val offset: Int)`。
- `:53` `enum class ShelfGuidance`：NONE / IMPORT_LOCAL / DISCOVER_SOURCE（三态）。
- `:78` `data class ShelfState`：lifecycle / orderKey / groupMode / anchor / selectedIds / books / guidance 七字段。
- `:90` `initial()`：INIT_LOADING、LAST_READ、NONE、anchor=null、空选中、空书、NONE。
- `:106` `emptyGuided(orderKey, groupMode)`：EMPTY、保留传入排序键与分组、anchor=null、空选中、空书、IMPORT_LOCAL。
- 增删 / 选中翻转 / 锚点裁剪归 `ShelfReducer`，不在本件。

## 三、本单新增文件（2 份，均在 core/src/test 下）

- `core/src/test/java/io/legado/app/core/compute/TextNormalizerTest.kt`（69 行，8 条 @Test）
- `core/src/test/java/io/legado/app/core/shelf/ShelfStateTest.kt`（133 行，8 条 @Test）

## 四、验收判据

- 两件各 ≥6 条 `@Test`（实测 8 / 8）。
- `git status --porcelain -- core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt` 与 `.../shelf/ShelfState.kt` 为空；两件 `git diff` 为空。
- `python3 data_scripts/kotlin-syntax-lint.py <两文件>` PASS。
- `python3 data_scripts/check-core-purity.py` PASS（rc=0）。
- `python3 data_scripts/check-test-fun-names.py` PASS（反引号名不含 `. : [ ] / ; < >`）。
- `python3 data_scripts/check-test-source.py core/src` ERROR=0 WARN=0。
- 测试名中文，不含 `/` 与小数点；断言绑真实行为值，无恒真断言。
