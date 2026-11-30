# 锚点卡 · 排查 androidTest 编译债（2026-11-30）

> 用途：androidTest 首次编译的失败真值与 393 错误的符号级根因回源。逐字引文禁转述；下任代理复核本卡前必须回仓库对照行号，或按 run id 重取 CI 日志。
> 报告：`docs/排查-androidTest编译债-2026-11-30.md`；提交：`a54d6c85`（建闸）、`a48816d6`（JDK 回退）。
> CI 真值：run `46439619564` @ `a48816d6`，job `AndroidTest compile gate (report-only)` id `141925936326` = failure。

## 一、闸的落点

文件：`.github/workflows/verify.yml`

- `:765` `androidtest-compile:` —— job 声明，`continue-on-error: true`（report-only）。
- `:827` `./gradlew :app:compileAppDebugAndroidTestKotlin --no-daemon --build-cache --stacktrace` —— 只编译，不跑 `connectedAndroidTest`。
- Step Summary 三项：`androidTest .kt 数`（`find app/src/androidTest -name '*.kt' | wc -l`）、`androidTest @Test 数`（`grep -rc '@Test' ... | awk`）、`编译错误数`（`grep -cE '^e: ' gradle-androidtest-compile.log`）。

## 二、实测真值（run 46439619564，job 141925936326）

- `grep -ac '^.*e: file://'` → **393**。
- `grep -ao 'e: file://[^:]*' | sort -u | wc -l` → **8**。
- 逐文件：`ReadRecordHistoryTest.kt` 250、`CoverStylePreviewUiTest.kt` 40、`BackupOptionsTest.kt` 27、`SourceOrderMetadataUpdateTest.kt` 23、`CodeSelectionUiTest.kt` 21、`RuleSelectionShareTest.kt` 21、`CoverTitleAdaptiveUiTest.kt` 9、`HighlightTriggerUiTest.kt` 2（合计 393）。

## 三、符号级根因

- `BackupConfigFragment`：`grep -rl "class BackupConfigFragment" app/src/main --include=*.kt` = **0**。
- `CoverFontConfigFragment`：同上 = **0**。
- `CoverConfigFragment`：同上 = **0**。
- 连带未解析符号（日志原文）：`findPreference`、`scrollToPreference`、`parent`、`title`、`order`、`summary`、`local_only`、`interval_days`、`enabled`。
- `grep -rc "findPreference" app/src/main --include=*.kt` 合计 **10** 处（该 API 存在，但这些测试的调用上下文已随 Fragment 被删而失效）。
- 结论：不是写错，是**测试对象已被删、测试仍留着**。

## 四、可测判据

- P1：`grep -c "compileAppDebugAndroidTestKotlin" .github/workflows/verify.yml` ≥ 1。
- P2：该 job 的 `continue-on-error` 为 `true`（`yaml.safe_load` 可验结构）。
- P3：转阻断的条件是「8 个死文件被处置 + 编译错误数 = 0」，两者缺一不可。
- P4：job 失败时整链仍可 `success`（run 46439619564 已验证：14 job 中 1 failure + 13 success → RUN completed success）。
- P5：Step Summary 必须出现三项计数（.kt / @Test / 错误数），否则等于没量化。

## 五、与 core 缺口的关系

同族但不同性质：core 157 条是「能编译能跑但没接 CI」，androidTest 333 条是「连编译都过不了」。
两者都由同一根因造成——**没有 CI 任务去碰这两个源集**，所以谁都不知道它们的状态。
区别决定处置不同：core 只加一条 gradlew 命令就可用；androidTest 要先清 393 错误，且即使清了也从未运行过。
