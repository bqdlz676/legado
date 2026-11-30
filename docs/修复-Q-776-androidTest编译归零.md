# 修复-Q-776 androidTest 编译归零

> 锚点卡：docs/锚点/Q-776-androidTest编译归零.md

## 守则回执

- 指纹：docs/机制-总控必读.md=87ee0e769078；docs/机制-子代理必读.md=393f2d9f249f；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=6ed1f64fac43
- 逐字引用 1：「**R57 一条缺陷一单**：只修任务书点名的那一条。发现别的缺陷 → 记进报告"交接"节，**不要动手改**。」（docs/机制-子代理必读.md:10）
- 逐字引用 2：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 3：「**grep 回证**：每一处改动后用 `grep -n` 贴出真实输出（证明代码真的写入、证明旧符号真的清零）。没贴 grep 的改动视为未改。」（docs/机制-子代理必读.md:20）
- 逐字引用 4：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 逐字引用 5：「**每处改动必须 `grep -n` / `sed -n` 贴真实输出**。」（docs/规范-工作模范样板.md:58，§9 正文）
- 适用条款：§0 R57 一条缺陷一单（只收 androidTest 编译归零，不补写 Compose 新测试）；§0 禁本地编译（未跑 gradle/gradlew/kotlinc/javac，静态核对代替）；§1 grep 回证（第三节贴原样输出）；§7.1 Kotlin 语法预检必跑（6 个改动文件 lint PASS）；样板 §9 改动贴真实输出；样板 §10 计数现场实测（错误数按 CI 日志去重现数，不沿用历史合计）；样板 §17 交付前单项 + 整体自检。

## 一、任务与范围

- 仓库 `/home/user/Doubao/chats/38454122521460994/legado`，分支 `wip/q549-q553-20261129`，基线 HEAD `e44c83d7`。
- 收口对象：云端 CI job `AndroidTest compile gate (report-only)` 步骤 `Compile androidTest sources`（`.github/workflows/verify.yml:766`、`:827`，任务 `:app:compileAppDebugAndroidTestKotlin`）的存量编译债。
- 文件域白名单：仅 `app/src/androidTest/**` 下 8 个出错文件；生产侧 `app/src/main/**`、`.github/workflows/**` 一律不碰。
- 未碰红线三件套：`PersonDetailActivity.kt` / `PersonDirectory.kt` / `AppearanceStore.kt`（开工前工作区既有 M 状态，属他单）。

### 1.1 错误分布复核（先复核，不照抄任务书）

- 取证：脚本 `data_scripts/fetch-ci-log.sh latest-failure` 取到的是 main 分支单测闸；本单另按 wip 分支拉取最近 run `46466152762`（sha `e44c83d`，2026-11-30T16:48:39Z）日志 zip，扫描 `androidtest-compile` job 分步日志，`e:` 行按 文件:行:列:消息 去重。
- 实测去重合计 **393**，与任务书及 `docs/排查-androidTest编译债-2026-11-30.md` 基线逐项吻合：

| 文件 | 任务书计数 | 本单复核去重计数 |
| --- | --- | --- |
| `ui/about/ReadRecordHistoryTest.kt` | 250 | 250 |
| `ui/widget/image/CoverStylePreviewUiTest.kt` | 40 | 40 |
| `help/storage/BackupOptionsTest.kt` | 27 | 27 |
| `ui/book/source/SourceOrderMetadataUpdateTest.kt` | 23 | 23 |
| `ui/book/source/CodeSelectionUiTest.kt` | 21 | 21 |
| `ui/association/RuleSelectionShareTest.kt` | 21 | 21 |
| `ui/widget/image/CoverTitleAdaptiveUiTest.kt` | 9 | 9 |
| `ui/book/read/HighlightTriggerUiTest.kt` | 2 | 2 |

> 说明：日志原始 `e:` 行数 786（主日志与分步日志各一份，去重后 393）；上表为去重口径。

## 二、改动清单（文件:处置 + before/after 行数）

> 分类复核：393 条 `e:` 的主因全部是 `unresolved reference`（被删类 / 绑定 / 视图 id / 资源）；其余派生错（`Cannot infer type for type parameter T`、`Cannot access internal …`、`performLongClick on receiver File` 等，按文件 44/17/3/6/2/6 条）均为 unresolved 失败后的级联报错，随主引用摘除一并消除，无一条独立的「参数签名不匹配 / 返回类型不符」B 类错。故本单无 B 类就地修签名项，处置均为 A（整文件删）或 C（方法级摘除被砍 UI 依赖）。

### 2.1 A 类 · 整文件删除（所测对象已不存在）

1. `app/src/androidTest/java/io/legado/app/ui/about/ReadRecordHistoryTest.kt`（998 → 删除，250 错）
   - 所测：旧 `ReadRecordActivity` XML 界面 + `ActivityReadRecordBinding` / `ItemReadRecordDisplayBinding` 两个 ViewBinding。
   - before：文件内 18 个 `@Test` 经 `launch()` 拿绑定、按行 `findRow(binding, ...)` 断言行视图。
   - after：文件整删；`ReadRecordActivity` 本体存活但已 Compose 重写（见 §3 证据），旧行视图与绑定类不复存在。
2. `app/src/androidTest/java/io/legado/app/ui/widget/image/CoverStylePreviewUiTest.kt`（245 → 删除，40 错）
   - 所测：`CoverFontConfigFragment`（旧 PreferenceFragment）挂在 `ConfigActivity` 的偏好树。
   - after：文件整删；`ConfigActivity` 为 Compose 壳，Fragment / Preference 树能力已砍。

### 2.2 C 类 · 方法级摘除（混存活逻辑测试的文件，只删被砍 UI 依赖方法）

3. `app/src/androidTest/java/io/legado/app/help/storage/BackupOptionsTest.kt`（437 → 304，-133，27 错）
   - 摘除：`manualChoiceConfirmsBeforeCreatingLocalAndWebDavArchives`、`settingsDialogKeepsTargetsIntervalAndEnablementAndMovesPasswordAboveActualPath` 两个 `@Test`；私有辅助 `launchSettings` / `clickPreference` / `screenshot` / `await`；字段 `scenario` 及 `tearDown` 内 `scenario?.close()`；死 import `BackupConfigFragment` / `ConfigActivity` / `ConfigTag`。
   - 保留：`automaticLocalBackup...`、`selectedCloudBackup...`、`actualArchiveRestoresAllHistoryOptions...`、`actualArchiveRestoresExplicitAutoSettings...`、`actualArchivePreservesReaderControls...` 5 个 `runBlocking(Dispatchers.IO)` 备份/还原逻辑测试，及 `assertArchive` / `putValue` 辅助。
4. `app/src/androidTest/java/io/legado/app/ui/book/source/SourceOrderMetadataUpdateTest.kt`（201 → 118，-83，23 错）
   - 摘除：`staleReplaceSwitchAndSelectionPreserveCommittedOrderAndMetadata`（ReplaceRule 侧）；死 import `ReplaceRule` 实体 / `ReplaceRuleActivity` / `ReplaceRuleAdapter` / `ReplaceRuleViewModel`。
   - 保留：`staleRssSwitchAndSelectionPreserveCommittedOrderAndMetadata`（RssSource 侧）与 `waitUntil` 辅助。
5. `app/src/androidTest/java/io/legado/app/ui/association/RuleSelectionShareTest.kt`（220 → 145，-75，21 错）
   - 摘除：`replacementSelectionSharesAnImportableFileIncludingItsPreviewSample`（ReplaceRule 侧）、`dictionarySelectionSharesTheCompleteUrlAndDisplayRule`（DictRule 侧）；死 import `DictRule` / `ReplaceRule` / `ReplacePreviewConfig` / `DictRuleActivity` / `DictRuleAdapter` / `ReplaceRuleActivity` / `ReplaceRuleAdapter`。
   - 保留：HighlightRule、TxtTocRule 两侧共享选择测试与 `shareSelection` 辅助。
6. `app/src/androidTest/java/io/legado/app/ui/code/CodeSelectionUiTest.kt`（1555 → 1397，-158，21 错）
   - 摘除：`oversizedJsLibOpensFromItsSourceFieldAndSavesWithoutLosingText`；死 import `BookSourceEditActivity` / `BookSourceEditAdapter` / `BookSourceEditViewModel`。
   - 保留：其余 19 个编辑/选择/预览测试（含 `sourcePreviewEditsReturnToTheSameBookAndRssCandidate...`，其走 `ImportBookSourceViewModel` / `ImportRssSourceViewModel`，不依赖被删 Adapter）。
7. `app/src/androidTest/java/io/legado/app/ui/widget/image/CoverTitleAdaptiveUiTest.kt`（496 → 349，-147，9 错）
   - 摘除：`fontSizeMenuPersistsAllFourPickersAcrossRecreation`、`recordCoverPreferencesCopyBothSelectedImagesThroughTheActivityResult`、`coverSettingsToggleUpdatesRuntimeImmediately` 三个 ConfigActivity Fragment 测试；私有辅助 `scrollCoverStylePreference`；死 import `CoverConfigFragment` / `CoverFontConfigFragment`。
   - 保留：5 个直接在 `AboutInkActivity` 内挂 `CoverImageView` 渲染像素的测试与 `glyphBounds` / `renderText` / `renderedCover` / `screenshot` / `getPixels` 辅助。
8. `app/src/androidTest/java/io/legado/app/ui/book/read/HighlightTriggerUiTest.kt`（585 → 529，-56，2 错）
   - 摘除：`manualHighlightCanClearEveryChannelAndReuseItsNoteAfterRecreation`（旧 XML 批注弹窗，`R.id.edit_note` / `R.id.btn_ok` 视图 id 驱动）。
   - 保留：其余 5 个长按选择 / 拖拽手柄 / 高亮样式测试。

## 三、grep 证据（原样输出）

### 3.1 被删生产类在 main 零声明（A/C 类判据）

```
$ for s in CoverFontConfigFragment BackupConfigFragment CoverConfigFragment ReplaceRuleAdapter ReplaceRuleViewModel DictRuleAdapter BookSourceEditAdapter BookSourceEditViewModel; do echo -n "$s: "; grep -rn "class $s\|object $s" app/src/main --include=*.kt | wc -l; done
CoverFontConfigFragment: 0
BackupConfigFragment: 0
CoverConfigFragment: 0
ReplaceRuleAdapter: 0
ReplaceRuleViewModel: 0
DictRuleAdapter: 0
BookSourceEditAdapter: 0
BookSourceEditViewModel: 0
```

### 3.2 旧绑定 / 布局 / 资源不存在

```
$ grep -rn "ActivityReadRecordBinding\|ItemReadRecordDisplayBinding" app/src/main
（无输出）
$ ls app/src/main/res/layout/ | grep read_record
item_rss_read_record.xml
$ grep -rn "edit_note" app/src/main
（无输出）
```

### 3.3 存活侧对照（保留测试依赖的类仍在 main）

```
$ for s in RssSourceAdapter RssSourceViewModel HighlightRuleAdapter TxtTocRuleAdapter CodeEditViewModel ImportBookSourceViewModel ImportRssSourceViewModel; do echo -n "$s: "; grep -rln "class $s" app/src/main --include=*.kt | head -1; done
RssSourceAdapter: app/src/main/java/io/legado/app/ui/rss/source/manage/RssSourceAdapter.kt
RssSourceViewModel: app/src/main/java/io/legado/app/ui/rss/source/manage/RssSourceViewModel.kt
HighlightRuleAdapter: app/src/main/java/io/legado/app/ui/highlight/HighlightRuleAdapter.kt
TxtTocRuleAdapter: app/src/main/java/io/legado/app/ui/book/toc/rule/TxtTocRuleAdapter.kt
CodeEditViewModel: app/src/main/java/io/legado/app/ui/code/CodeEditViewModel.kt
ImportBookSourceViewModel: app/src/main/java/io/legado/app/ui/association/ImportBookSourceViewModel.kt
ImportRssSourceViewModel: app/src/main/java/io/legado/app/ui/association/ImportRssSourceViewModel.kt
```

### 3.4 旧宿主已 Compose 重写（片段 KDoc / 代码）

```
$ grep -n "ComposeView\|setContent" app/src/main/java/io/legado/app/ui/about/ReadRecordActivity.kt
32:import androidx.compose.ui.platform.ComposeView
93:        setContentView(ComposeView(this).apply {
94:            setContent {
$ grep -n "不再承载 Fragment" app/src/main/java/io/legado/app/ui/config/ConfigActivity.kt
38: * 设置壳（新写 Compose 宿主，不再承载 Fragment / Binding / Preference 树）。
$ sed -n 36p app/src/main/java/io/legado/app/ui/config/sections/CoverFontSection.kt
 * 封面字体分区（对应旧 pref_config_cover_font.xml + CoverFontConfigFragment）。
```

### 3.5 被删符号在 androidTest 全仓零残留

```
$ grep -rn "ActivityReadRecordBinding\|ItemReadRecordDisplayBinding\|CoverFontConfigFragment\|BackupConfigFragment\|ReplaceRuleAdapter\|ReplaceRuleViewModel\|DictRuleAdapter\|BookSourceEditAdapter\|BookSourceEditViewModel\|CoverConfigFragment\|edit_note" app/src/androidTest --include=*.kt
（无输出，rc=1）
```

### 3.6 无新增 @Ignore；构建脚本未放宽

```
$ grep -n "@Ignore" <6 个改动 kt 文件>
（无输出，rc=1）
$ git status --porcelain .github
（无输出）
$ grep -n "allWarningsAsErrors\|Werror" app/build.gradle build.gradle gradle.properties
（无输出）
```

### 3.7 本单改动清单（git 静态核对）

```
$ git status --porcelain app/src/androidTest
 M app/src/androidTest/java/io/legado/app/help/storage/BackupOptionsTest.kt
 D app/src/androidTest/java/io/legado/app/ui/about/ReadRecordHistoryTest.kt
 M app/src/androidTest/java/io/legado/app/ui/association/RuleSelectionShareTest.kt
 M app/src/androidTest/java/io/legado/app/ui/book/read/HighlightTriggerUiTest.kt
 M app/src/androidTest/java/io/legado/app/ui/book/source/SourceOrderMetadataUpdateTest.kt
 M app/src/androidTest/java/io/legado/app/ui/code/CodeSelectionUiTest.kt
 D app/src/androidTest/java/io/legado/app/ui/widget/image/CoverStylePreviewUiTest.kt
 M app/src/androidTest/java/io/legado/app/ui/widget/image/CoverTitleAdaptiveUiTest.kt

$ git diff --stat app/src/androidTest
 .../help/storage/BackupOptionsTest.kt            | 133 ---
 .../about/ReadRecordHistoryTest.kt                | 998 ---------------------
 .../association/RuleSelectionShareTest.kt        |  75 --
 .../book/read/HighlightTriggerUiTest.kt          |  56 --
 .../book/source/SourceOrderMetadataUpdateTest.kt |  83 --
 .../code/CodeSelectionUiTest.kt                  | 158 ----
 .../widget/image/CoverStylePreviewUiTest.kt      | 245 -----
 .../widget/image/CoverTitleAdaptiveUiTest.kt     | 147 ---
 8 files changed, 1895 deletions(-)
```

### 3.8 Kotlin 语法预检

```
$ python3 data_scripts/kotlin-syntax-lint.py <6 个改动 kt 文件>
KOTLIN-LINT: PASS（6 个文件）
```

## 四、二阶 / 三阶影响

- **直接效果**：8 个出错文件中，被删类 / 资源引用全部从 androidTest 源集移除；静态扫描无旧符号残留；6 个存活文件保留的测试所依赖的 Adapter / ViewModel / 组件均在 main 命中。
- **连带影响**：
  - 被删的 2 整文件 + 6 文件中的 11 个测试方法，其覆盖的旧 XML / Preference / RecyclerView 行为在新 Compose 界面上本就不可达；删除不损失任何对现行生产代码的回归保护。
  - 保留的仪器测试仍走旧 Espresso + Adapter 反射口径（`findViewById<RecyclerView>(R.id.recycler_view).adapter as XxxAdapter`）；这些宿主（RssSourceActivity / HighlightRuleActivity / TxtTocRuleActivity / CodeEditActivity 等）尚未 Compose 化，本单不动。
  - `BackupOptionsTest` 摘除 UI 方法后，`scenario` 字段与 4 个 UI 辅助一并移除；保留的 5 个 IO 方法不触碰 Activity，无连带破坏。
- **用户行为 / 复杂度 / 维护成本**：本单只减测试债、不增新抽象；存活测试集合缩小，后续模拟器仪器跑批的体量同步减小。旧设置 Fragment / Adapter 已在生产侧删除，测试侧残留清零后，不再有「测试引用死类」的认知负担。

## 五、反例与边界（假设本单判断错了会怎样）

1. **某被删类其实仍存活（仅改名/换包）**：反例风险——把存活类的测试误删。复核口径：`grep -rn "class <X>\|object <X>" app/src/main` 八类全部 0 命中；对照注释指向新 Compose 分区/屏（`CoverFontSection` / `BackupSection` / `CoverSection` / `ReplaceRuleScreen` / `DictRuleScreen` / `SourceEditScreen`），旧类名只出现在对照注释里。若 CI 复核发现某旧类仍有同名声明，需回滚对应删除。
2. **保留方法其实也依赖被删类，只是编译器未报**：反例风险——摘除不彻底。复核口径：CI 既有错误清单按文件列全，保留方法所在行号未出现在 `e:` 清单；本单 §3.5 全仓残留 grep 零命中；保留方法引用的存活类已在 §3.3 逐一 grep 命中。
3. **未使用 import 指向已删类型**：反例风险——删方法后留下指向死类的 import，照样编译红。复核口径：6 个文件保留的 `io.legado` import 已批量回 main 验声明；残留未使用 import 均指向仍存活的 androidx / io.legado 类型（`androidx.preference.Preference` 等），本仓未开 `-Werror`，仅告警。
4. **空数据 / 断网 / 同名消歧等运行期边界**：本单不运行测试，不涉及运行期兜底；保留测试的夹具与断言口径原样未改。

## 六、认知成本

- 本单未新增任何概念、抽象或公开入口；只做删除与方法摘除。
- 接手人需知：androidTest 下现存两类口径——未 Compose 化宿主的 Espresso/Adapter 旧测试（保留），与已 Compose 化宿主的旧界面测试（本单已清）；新写仪器测试应跟新 Compose 组件口径，不再回补旧 Fragment/Adapter 反射。
- 命名上无新增符号；被删类名仅存于生产侧对照注释，可在后续注释清扫单统一整理。

## 七、未验证项

- **编译真值待 CI**：沙箱禁本地编译（未跑 gradle/gradlew/kotlinc/javac），`:app:compileAppDebugAndroidTestKotlin` 是否零错，须以云端 CI 该闸复跑结论为准；本单仅静态核对（grep / lint / 括号配平）。
- 保留的仪器测试能否在模拟器真实通过、断言是否仍成立，未验证（本闸只编译不执行）。
- 摘除后残留的未使用 import 清单未逐一清理（见 §5.3），不影响编译；是否告警取决于编译器配置，已 grep 确认无 `-Werror`。

## 八、交接（发现但未改）

- **跨模块**：`CodeEditActivity` / 导入弹窗侧的仪器测试口径仍依赖旧 `CodeEditViewModel` 等存活类；后续这些宿主 Compose 化时，对应保留测试需另立单重写，不在本单。
- **跨模块**：`ui/association/SourceManualReplacementUiTest.kt:49,412` 仍 `ActivityScenario.launch(ReplaceRuleActivity::class.java)`，并按 `RecyclerView` + 通用 `RecyclerAdapter<*, *>` 取行；`ReplaceRuleActivity` 本体存活（Compose 壳），该文件不在本次 8 文件错误清单内、编译通过；其运行期能否在新界面取到旧行视图，留待仪器跑批或后续 Compose 化收口单复核，本单未改。
- **跨模块**：旧 `pref_config_*.xml` / 旧 Adapter 的资源与类若在生产侧仍有残留文件未清，本单只扫测试侧；生产侧历史包袱清理归对应模块单。
- **待裁**：被删旧界面的新 Compose 覆盖缺口（封面字体/备份/封面分区、替换规则/词典规则选择分享、书源编辑 jsLib 编辑流、批注弹窗编辑流）是否补 Compose 仪器测试，需规格排期，本单不补写。

## 新发现问题

- 备份/封面/替换/词典/书源编辑五组旧界面测试随 Compose 重写整体失效，旧 Espresso + Adapter 反射口径在新组件上不可用——已入队：待新 Compose 界面稳定后另立单补仪器覆盖。
- `BackupOptionsTest` 等文件摘除后残留一批未使用 import（espresso / Preference / ActivityScenario / CountDownLatch 等），编译仅告警——已入队：后续 lint 清扫单统一剪枝，本单不扩大战场。
- 批注弹窗 `HighlightNoteDialog` 已 Compose 化但无 Compose test tag，旧 `withId(R.id.edit_note)` 口径无法迁移——待裁：是否给 `ToolTextField` 暴露测试标签以支持 Compose 仪器测试。
- 生产侧对照注释仍点名旧 Fragment/Adapter 类名（如 `CoverFontSection.kt:36`），无代码引用——已处置：本单测试侧残留已清零；注释留待文档清扫单统一更新。
