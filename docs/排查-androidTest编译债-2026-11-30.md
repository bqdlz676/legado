锚点卡：docs/锚点/排查-androidTest编译债-2026-11-30.md

# 排查 · androidTest 333 条仪器测试的编译债首次量化（2026-11-30）

## 一、问题

`app/src/androidTest` 下 62 个 .kt / 333 个 `@Test`，自仓库存在以来**从未被 CI 编译过**（`grep -c "connectedAndroidTest|androidTest|instrumentTest" verify.yml` 在接入前 = 0）。
2026-11-30 新增 `androidtest-compile` job（仅 `:app:compileAppDebugAndroidTestKotlin`，不跑仪器测试）后首次真编译，**直接失败**。

## 二、实测数据（CI run `46439619564` @ `a48816d6`，job `AndroidTest compile gate`）

- 编译错误总数：**393 行 `e:`**。
- 出错文件数：**8 个**（即 62 个文件里 8 个根本编译不过）。
- 错误分布（按文件）：

| 文件 | 错误行数 |
| --- | --- |
| `ui/about/ReadRecordHistoryTest.kt` | 250 |
| `ui/widget/image/CoverStylePreviewUiTest.kt` | 40 |
| `help/storage/BackupOptionsTest.kt` | 27 |
| `ui/book/source/SourceOrderMetadataUpdateTest.kt` | 23 |
| `ui/code/CodeSelectionUiTest.kt` | 21 |
| `ui/association/RuleSelectionShareTest.kt` | 21 |
| `ui/widget/image/CoverTitleAdaptiveUiTest.kt` | 9 |
| `ui/book/read/HighlightTriggerUiTest.kt` | 2 |

- 根因（符号级）：这些测试引用 Legado 原版设置页的 `PreferenceFragment` 家族，而改版已砍掉：

  - `BackupConfigFragment` → `grep -rl "class BackupConfigFragment" app/src/main --include=*.kt` = **0 处**。
  - `CoverFontConfigFragment` → 同样 **0 处**。
  - `CoverConfigFragment` → 同样 **0 处**。
  - 连带 `findPreference` / `scrollToPreference` / `parent` / `title` / `order` / `summary` 等 Preference API 调用全部 `Unresolved reference`。

  即：这不是「写错了」，而是**测试对象已被删除、测试代码还留着**——333 条里有约 1/8 的文件是纯死代码。

## 三、二阶、三阶影响推演（含「改坏」反推：若直接删这 8 个文件会丢历史，若重建 Fragment 则与「不要 Legado UI」总方向冲突）

- 二阶：`androidtest-compile` 若一上来就阻断，CI 会立刻全红且无法通过（393 错误不是一天能清完的），所以必须是 report-only；但 report-only 又意味着「绿」不再等于「全绿」，口径必须显式写明。
- 二阶：`app/src/androidTest` 其余 54 个文件**可能也有隐藏错误**——本次编译在 8 个文件报错后仍继续，但 Kotlin 编译失败时会跳过部分阶段，54 个「未报错」的文件只证明「目前没被报错」，不等于「一定能过」。
- 三阶：这 333 条测试即使编译通过也**从未运行过**，其断言是否与当前实现一致完全未知；清理这 8 个死文件不能顺带证明其余 285 条有效，需要另有一次「跑起来」的投入（模拟器/KVM），成本远高于编译。
- 三阶：若直接删这 8 个文件，会丢掉「这些设置页曾经存在」的历史信息；若保留并修，需要重建 `BackupConfigFragment` 等已被有意删除的类——与「改版不要 Legado UI」的总方向冲突。故本单只量化，不裁决去留。

## 四、本单的处置

- 只建闸 + 量化，不改任何测试代码（避免在没有产品裁决前删/改 333 条中的任何一条）。
- job 保持 `continue-on-error: true`，失败只写 Step Summary（`androidTest .kt 数` / `@Test 数` / `编译错误数` + 前 30 行 `e:`），不阻断整链。
- 转阻断的条件写死：**8 个死文件被处置（删除或修好）且编译错误数归零**，再改 `continue-on-error: false`。

## 五、验证（CI 真值）

- run `46439619564` @ `a48816d6`：`AndroidTest compile gate (report-only)` = **failure**，`continue-on-error` 生效，整链 `completed success`，其余 13 job 全 success。
- 同 run `Core unit tests (pure JVM)` = success，日志 `core 测试总条数=157 failures=0 errors=0 skipped=0 XML=17`，JDK 走预装分支 `JAVA_HOME_21_X64`。
- `Aggregate & assert test totals` = success，输出 `基线(台账)=3185  执行总条数=4072  failures=0  errors=0  skipped=0`。

## 六、新发现问题

1. **已入队**：8 个 androidTest 死文件（393 错误）需要产品口径裁决——删除 vs 重建被砍的设置页。状态：待裁。
2. **已入队**：其余 54 个 androidTest 文件未验证有效性，仅「未被报错」。状态：待裁。
3. **已修**：`verify.yml` 的 `core-unit-tests` 与 `androidtest-compile` 曾硬性要求镜像预装 JDK21（照抄分片 job 的并发限流约束），已改为「预装优先 + setup-java 回退」（`a48816d6`）。状态：已修。
4. **已闭环**：`docs/锚点/修复-CI漏跑core单测-2026-11-30.md` 此前实际缺盘（`git ls-files docs/锚点 | grep core单测` = 0），已补建（`0cf12bac`）。状态：已闭环。
5. **待裁**：`data_scripts/core-test-baseline.json` 现为 157，而 `core/schedule/` 39 条已入库（`467a8084`）使实测为 196；需在 CI 跑绿 196 后再把基线调到 196。状态：待裁。

## 七、守则回执

结论：androidTest 编译债 **393 错误 / 8 死文件**（引用已被砍的 BackupConfigFragment 等设置页），本单只建 report-only 闸量化，不改测试、不删文件；转阻断的前提是 8 文件处置完且错误归零。

- W9（每处改动贴真实输出）：§二 的 393 / 8 文件 / 250 等计数、§五 的 run id 与日志原文均为 curl 抓取后 grep -a 原文。
- W10（计数现场实测）：`grep -ao 'file://.../androidTest/[^:]*' | sort | uniq -c` 得 8 行；`grep -ac '^.*e: file://'` = 393；`grep -rl "class BackupConfigFragment" app/src/main` = 0。
- W11（两道独立验收）：本单为排查方，去留裁决交产品/总控，禁自评「该删」。
- W13（禁本地编译）：全程零 gradlew/gradle/javac/kotlinc；编译真值唯一来源是云端 job `141925936326`。
- W17（交付前自检）：单项自检（三闸实跑，见下）+ 整体自检（run 46439619564 十四 job 逐条核对）。
- 回执锚点：`.github/workflows/verify.yml:827`；`data_scripts/assert-core-tests.py:27`；提交 `a48816d6` / `a54d6c85` / `0cf12bac`；命令 `python3 data_scripts/check-report-fields.py docs/排查-androidTest编译债-2026-11-30.md`。

### 跨文件证据锚点（可逐条回源）

- `data_scripts/assert-core-tests.py:27` —— `RESULT_GLOB`：core 结果只认 core 自己的目录，不与 app 混算（同族对照）。
- `data_scripts/assert-core-tests.py:81` —— `if skipped > 0:`：跳过即判红，防「0 条执行也绿」。
- `core/src/test/java/io/legado/app/core/shelf/ShelfOrderPolicyTest.kt:157` —— `tags = listOf("诗词","唐宋")`：该行原为 Swift 字面量，能活到 2026-11-30 即「core 从未编译」的铁证。
- `docs/修复-CI漏跑core单测-2026-11-30.md:134` —— 同族缺口的记录节标题「同族第二个缺口：androidTest 333 条仪器测试从未被编译」。
- `docs/修复-CI漏跑core单测-2026-11-30.md:152` —— 「覆盖全景（本轮起）」小节：编译/执行两侧各覆盖哪些源集。
