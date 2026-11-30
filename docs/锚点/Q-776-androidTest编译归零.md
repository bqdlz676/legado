# 锚点卡 · Q-776 androidTest 编译归零（:app:compileAppDebugAndroidTestKotlin 零错）

> 前置设计费。来源：任务书《Q-776 androidTest 编译归零》；基线分支 `wip/q549-q553-20261129`，HEAD `e44c83d7`；CI 闸 job `AndroidTest compile gate (report-only)`，步骤 `Compile androidTest sources`（`.github/workflows/verify.yml:766`、`:827`，任务 `:app:compileAppDebugAndroidTestKotlin`）。
> 目标：让 androidTest 源集编译零错；不跑仪器测试、不改生产代码、不放宽编译闸。

## 一、逐字引文（文件::符号）

- `docs/排查-androidTest编译债-2026-11-30.md::二`：「编译错误总数：**393 行 `e:`**。出错文件数：**8 个**」。
- `.github/workflows/verify.yml:827`：「`./gradlew :app:compileAppDebugAndroidTestKotlin --no-daemon --build-cache --stacktrace 2>&1 | tee gradle-androidtest-compile.log`」（本单不动该步骤）。
- 任务书判定口径 A：「引用已被删除的生产类/资源（如 PreferenceFragment 家族、已砍设置页 Fragment、已改名实体）→ 该测试所测对象已不存在，删除该测试文件（或整类），在回执里写明「所测类 X 已在本仓库删除，证据：grep -rn 'class X' app/src/main 无命中」」。
- 任务书判定口径 B：「生产 API 签名变化、测试少量改动可修 → 就地修测试（只改 androidTest 侧，禁改 app/src/main 以迁就测试）」。
- 任务书红线：「禁止「加 @Ignore」冒充通过；禁止改 app/src/main 生产代码来让测试编译；禁止在 build.gradle 里关掉 androidTest 编译。」

## 二、机械判据（≥5，全部可被 grep / lint / git 复现）

1. **删除文件清单与 CI 错误数对齐**：CI run `46466152762` @ `e44c83d` 去重后 393 条 `e:`，8 文件计数 250/40/27/23/21/21/9/2；本单删除 2 整文件（ReadRecordHistoryTest 250、CoverStylePreviewUiTest 40），方法级摘除覆盖其余 6 文件全部错误点。复现：`grep -c "e:"` 于归档日志；本报告第三节贴去重计数表。
2. **被删生产类在 main 零声明**：`grep -rn "class <X>\|object <X>" app/src/main --include=*.kt` 对 CoverFontConfigFragment / BackupConfigFragment / CoverConfigFragment / ReplaceRuleAdapter / ReplaceRuleViewModel / DictRuleAdapter / BookSourceEditAdapter / BookSourceEditViewModel 均为 0 命中；旧 XML 布局 `activity_read_record.xml` / `item_read_record_display.xml` 不存在（`ls app/src/main/res/layout | grep read_record` 仅余 `item_rss_read_record.xml`）。
3. **被删符号在 androidTest 全仓零残留**：`grep -rn "ActivityReadRecordBinding\|ItemReadRecordDisplayBinding\|CoverFontConfigFragment\|BackupConfigFragment\|ReplaceRuleAdapter\|ReplaceRuleViewModel\|DictRuleAdapter\|BookSourceEditAdapter\|BookSourceEditViewModel\|CoverConfigFragment\|edit_note" app/src/androidTest --include=*.kt` 零命中（rc=1）。
4. **无新增 @Ignore**：6 个改动文件 `grep -n "@Ignore"` 零命中；未用任何注解跳过测试。
5. **构建脚本 / CI 闸未放宽**：`git status --porcelain .github` 空；`app/build.gradle` 未出现在本单改动清单；未注释、未关闭 `compileAppDebugAndroidTestKotlin`，未减依赖。
6. **app/src/main 零改动（本单口径）**：本单写入路径仅 `app/src/androidTest/**`；`git diff --name-only app/src/main` 所列 3 个 M 文件（PersonDirectory.kt / AppearanceStore.kt / PersonDetailActivity.kt）为本单开工前工作区既有他单改动，本单未读未写。
7. **机检**：`python3 data_scripts/kotlin-syntax-lint.py <6 个改动 kt>` PASS（rc=0）；括号配平 / 条件尾逗号 / 符号出处 S1–S8 全过。
8. **保留侧依赖存活**：保留测试引用的 RssSourceAdapter / RssSourceViewModel / HighlightRuleAdapter / TxtTocRuleAdapter / CodeEditViewModel / ImportBookSourceViewModel / ImportRssSourceViewModel 均 `class` 声明在 main 命中（报告第四节列路径）。

## 三、逐文件处置落点（错误数 → 处置 → 依据）

| androidTest 文件 | CI 错误数 | 处置 | 依据（grep 可复现） |
| --- | --- | --- | --- |
| `ui/about/ReadRecordHistoryTest.kt` | 250 | A 删整文件 | `ActivityReadRecordBinding` / `ItemReadRecordDisplayBinding` main 零命中；`ReadRecordActivity.kt:93` 已 `setContentView(ComposeView...)`，旧 XML 行布局不存在 |
| `ui/widget/image/CoverStylePreviewUiTest.kt` | 40 | A 删整文件 | `CoverFontConfigFragment` main 类声明零命中；`ConfigActivity.kt:38` KDoc「不再承载 Fragment / Binding / Preference 树」，旧 `preferenceScreen/listView/scrollToPreference` 能力已砍 |
| `help/storage/BackupOptionsTest.kt` | 27 | C 方法级删：删 2 个旧设置 UI 测试 + launchSettings/clickPreference/screenshot/await 辅助 + scenario 字段；保留 5 个 IO 备份/还原逻辑测试 | `BackupConfigFragment` 类声明零命中；存活侧 `Backup` / `Restore` / `BackupConfig` / `AppWebDav` 仍被保留方法直接调用 |
| `ui/book/source/SourceOrderMetadataUpdateTest.kt` | 23 | C 方法级删：删 ReplaceRule 侧 1 个测试 + 4 个死 import；保留 RssSource 侧测试 | `ReplaceRuleAdapter` / `ReplaceRuleViewModel` 类声明零命中；存活侧 `RssSourceAdapter` / `RssSourceViewModel` 类声明在 main 命中 |
| `ui/association/RuleSelectionShareTest.kt` | 21 | C 方法级删：删 ReplaceRule、DictRule 2 个测试 + 7 个死 import；保留 Highlight、TxtToc 两侧测试 | `DictRuleAdapter` / `ReplaceRuleAdapter` / `ReplaceRuleActivity` / `DictRuleActivity` main 零声明；存活侧 `HighlightRuleAdapter` / `TxtTocRuleAdapter` 命中 |
| `ui/code/CodeSelectionUiTest.kt` | 21 | C 方法级删：删 oversizedJsLib 1 个测试 + 3 个死 import；保留其余 19 个测试 | `BookSourceEditAdapter` / `BookSourceEditViewModel` 类声明零命中；`BookSourceEditActivity.kt:75` 主控已换 `SourceEditViewModel`，旧 RecyclerView 编排不存在 |
| `ui/widget/image/CoverTitleAdaptiveUiTest.kt` | 9 | C 方法级删：删 3 个 ConfigActivity Fragment 测试 + scrollCoverStylePreference 辅助 + 2 个死 import；保留 5 个直接渲染 CoverImageView 的测试 | `CoverConfigFragment` / `CoverFontConfigFragment` 类声明零命中；存活侧 `CoverImageView` / `BookCover` 渲染路径未变 |
| `ui/book/read/HighlightTriggerUiTest.kt` | 2 | C 方法级删：删 note 弹窗 1 个测试；保留其余 5 个选择/高亮测试 | `R.id.edit_note` main 资源零命中；`HighlightNoteDialog.kt:93` 已 ComposeView 重写，`ToolTextField` 无视图 id，旧 Espresso `withId` 驱动能力不存在 |

## 四、兜底边界表

| 边界情形 | 处置口径 | 备注 |
| --- | --- | --- |
| 存活方法与被删方法混在同一文件 | 只摘被删方法与其私有辅助 / 死 import；存活方法一字未改，保留其既有断言口径 | 未整文件误删逻辑测试 |
| 被删类在 main 仅存注释提及 | 以「`class`/`object` 声明零命中」为准，注释提及不视为存活类 | 见 CoverFontSection.kt:36 等对照注释 |
| 保留方法引用的资源 id / Adapter 方法签名 | 以 CI 既有错误清单为准：未列在 8 文件错误内即编译通过；本单不改保留侧任何调用 | 编译真值仍待 CI 复核 |
| 清理后残留未使用 import | 均指向仍存活的 androidx / io.legado 类型，Kotlin 仅告警不报错；本仓未开 allWarningsAsErrors（`app/build.gradle` grep 零命中） | 留待后续 lint 清扫单，不在本单扩大战场 |
| 被删测试所覆盖的行为是否有新测试接管 | 旧 XML/Preference 行为随 Compose 重写已无对应物；新 Compose 界面的仪器覆盖另立单，本单不补写 | 交接节登记 |

## 五、取舍与不做

- 不改 `app/src/main` 任何生产代码来迁就测试；不新增 `@Ignore`；不动 `.github/workflows`；不 commit / push。
- 不把旧 Fragment/Adapter 测试「翻译」成 Compose 测试（属新功能覆盖，超出本单编译归零范围）。
- 保留的仪器测试是否能在模拟器真实跑过，不在本单判定；本单只收「编译得过」这一最低底线。
