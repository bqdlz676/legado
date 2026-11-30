# 锚点卡 · Q-825 人物 Sheet 五段装配纯函数 JVM 单测

> 前置：Q-821（五段定序纯函数 `buildPersonSheetSections` + `PersonSheetResolver` 接口）已落盘。本单只补 JVM 测试，生产代码零改动；被测源码 `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt` 只读参考。
> 文件域：仅 `app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt` + 本单 docs。红线：不碰 `app/src/main/**`；不 commit / push；禁本地编译。

## 一、逐字引文（文件::符号）

- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:35-41`：`enum class PersonSectionKind { ACTION, CAST, TIMELINE, ARCHIVE, DOUBLETS }`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:50-57`：`data class PersonSheetSection(kind, title, lines, labels, links, boldFirst)`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:63-82`：`interface PersonSheetResolver` 六方法 `profileOf / appearancesOf / coAppeared / candidatesOf / displayNameOf / currentBookId`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:108`：`private const val CAST_LIMIT = 8`；`:111`：`private const val LINE_TRIM = 45`。
- `app/src/main/java/io/legado/app/ui/book/read/ink/PersonSheetSections.kt:132-167`：`internal fun buildPersonSheetSections(request, resolver)`，五段依次入列、空段不入列。
- `app/src/main/java/io/legado/app/ui/components/HalfSheetModel.kt:179`：`const val MISSING_TEXT: String = "无载"`。

## 二、机械判据（≥6，全部可被 grep / lint 命中）

1. **测试件存在且 9 个 @Test**：`grep -c "@Test" app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt` 应为 9；`grep -n "fun \`" PersonSheetSectionsTest.kt` 命中 9 条反引号中文方法名。
2. **五段定序断言可 grep**：`grep -n "PersonSectionKind.ACTION\|PersonSectionKind.CAST\|PersonSectionKind.TIMELINE\|PersonSectionKind.ARCHIVE\|PersonSectionKind.DOUBLETS" PersonSheetSectionsTest.kt` 在例 1 断言序列（L158-162）与例 2 剩余段序列（L218/221-224）命中，顺序与生产枚举 L35-41 一致。
3. **同场上限 8 可 grep**：`grep -n "CAST_LIMIT\|co.take(limit)\|assertEquals(8" PersonSheetSectionsTest.kt` 命中桩截断与 `assertEquals(8, cast.lines.size)`；生产侧 `coAppeared(key, CAST_LIMIT)` 见 PersonSheetSections.kt:187，常量 L108。
4. **当前书分桶断言可 grep**：`grep -n "异书章节甲\|异书章节乙\|沛县起事\|垓下合围" PersonSheetSectionsTest.kt` 命中例 4 四条文案断言；生产过滤 `it.bookId == bookId` 见 PersonSheetSections.kt:213。
5. **档案兜底文案逐字可 grep**：`grep -n "无载" PersonSheetSectionsTest.kt` 命中例 6 五行「无载」；文案出处 HalfSheetModel.kt:179 `MISSING_TEXT = "无载"`，生产落值点 PersonSheetSections.kt:262。
6. **容错三路抛异常可 grep**：`grep -n "IllegalStateException\|onCo\|onCandidates\|onAppearances" PersonSheetSectionsTest.kt` 命中例 8 三个异常回调；生产收敛点 L187-188 / L210 / L293-294。
7. **personId null 透传可 grep**：`grep -n "profilePersonIdArg\|assertNull" PersonSheetSectionsTest.kt` 命中例 9 参数记录与 null 断言；生产调用点 PersonSheetSections.kt:137。
8. **文件域与机检**：`git status --porcelain app/src/main` 不含本单新增测试件；`python3 data_scripts/kotlin-syntax-lint.py app/src/test/java/io/legado/app/ui/book/read/ink/PersonSheetSectionsTest.kt` PASS；`wc -l` ≤600（实测 363）；`grep -nE "import androidx|0x[0-9A-Fa-f]{8}|foundation.layout.weight" PersonSheetSectionsTest.kt` 零命中。

## 三、口径与取舍

- 桩 `coAppeared` 按 `limit` 截断：生产限流在 resolver 出口（`PersonDirectory.coAppearedPersonIds(personId, limit)`），装配层只透传 `CAST_LIMIT`；桩复刻该限流口径，例 3 才能验证装配层传的上限值为 8。
- 例 5 按实际源码断言「TIMELINE 段省略」，未自造兜底文案；任务书「兜底文案出现」口径偏差登记回执「新发现问题」待裁。
- 本单不重复覆盖 links 编码（`person:<主键>` 前缀）：该面由同目录 `PersonSheetLinkTest.kt`（另一在飞单）断言，避免两单绑死。

## 四、兜底边界表

| 边界情形 | 测试兜法 | 源码依据 |
| --- | --- | --- |
| excerpt / detail 双空 | 例 2 断言 ACTION 段省略，其余段次序不变 | actionLine L170-178；入列 L143 |
| 共现 12 人 | 例 3 断言 CAST 恰好 8 行 | CAST_LIMIT L108；coAppeared L187 |
| 混入他书出场 | 例 4 断言他书章节文案不入时间轴 | 过滤 L213；排序 L214 |
| 出场为空 | 例 5 断言 TIMELINE 段省略 | 空段返空 L215-217；不入列 L156-158 |
| 档案全空 | 例 6 断言本名回退称呼、其余五行「无载」 | 回退 L249/L251；MISSING_TEXT L262 |
| 候选仅本人 | 例 7 断言 DOUBLETS 段省略 | 剔本人 L295；空段 L296-297 |
| 三路取值抛异常 | 例 8 断言装配不炸、对应段按空 | runCatching L187/L210/L293 |
| personId 为 null | 例 9 断言 profileOf 收到 null、不崩 | L137/L138；ReaderDetailRequest.kt:54 |

## 五、取舍与不做

- 不改生产代码可见性、不反射 private 常量；`LINE_TRIM = 45` 截断分支未构造 >45 字用例，留待后续单。
- 未本地编译、未跑单测；编译与显示真值以云端 CI 为准。
