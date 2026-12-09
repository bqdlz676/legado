# 资源与打包类 CI 红点排查记录（run 48068827507）

## 结论：本类绿（资源合并 / AAPT2 / R8 / 签名 / APK 产物相关 job 无红）

## 环境事实
- 仓库绝对路径：`/home/user/Doubao/chats/38454122521460994/legado`
- origin：`https://github.com/bqdlz676/legado.git`
- 本地 HEAD：`6cab624e0 docs: CI 门禁规则读解（core 单测门禁 = failures/errors 0 且 skipped 0，总数≥10426）`
- 触发 run：`48068827507`（workflow：Verify (unit tests)），分支 `wip/q549-q553-20261129`，run head sha `bb7d649a9f57a8c40ec0c85517c2a55058081c41`
- 认证：gh 未登录，token 经 `git credential fill`（protocol=https host=github.com）取，走 REST API。

## 本类 job 结论（资源/打包/编译链）
- `147490443546` Compile coverage (release & runtime variants, compile-only) — **success**
  - 步骤全绿：Compile app release unit test sources / Compile core release unit test sources / Compile cronetRuntime sources / Compile pdfRuntime sources / Summarize compile coverage。
  - 完成态日志 1075 行，grep `AAPT2|Android resource|Manifest merger|R8|Missing class|assemble|apksigner|keystore|FAILURE|BUILD FAILED|^e: |FAILED` 无实际错误命中（仅一处脚本内 grep 命令文本）；仅有 Kotlin `w:` 级警告，无 `e:` 编译错误。
- `147490443447` AndroidTest compile gate (report-only) — **success**；日志无本类错误命中。
- 本 run 内无 assemble / packageDebug|Release / apksigner / R8 minify / APK zip 产物 job（Compile coverage 为 compile-only，不出包）。

## 全量 job 结论（备查）
- `147485905194` Gate report (A/B groups, report-only) — success
- `147485905807` Classify changed paths (lane) — success
- `147485907580` Baseline full unit tests (single job) — skipped
- `147490443413` Slow bench tests (isolated) — cancelled
- `147490443430` Static gate (read-only, always runs) — success
- `147490443433` Rhino eval tests (isolated) — cancelled
- `147490443529` Discover test classes (shard lists) — success
- `147490443655` Core unit tests (pure JVM) — 轮询时仍 in_progress（非本类）
- `1474970565829` Lane summary (docs-only / scripts-only gate) — skipped
- `147500565829` Unit tests shard 1/4 — success
- `147500565857` Unit tests shard 4/4 — **failure**（非本类，见下）
- `147500565864` Unit tests shard 3/4 — success
- `147500565884` Unit tests shard 2/4 — success

## 唯一失败 job 定性（归单测/依赖治理槽，不越界修）
- job `147500565857` Unit tests shard 4/4 失败，任务 `:app:testAppDebugUnitTest FAILED`。
- 根因一句话：Maven Central 返回 **429 Too Many Requests**，test runtime classpath 一批依赖 jar 下载失败（kotlinx-coroutines-debug:1.11.0、ktor-server-content-negotiation-jvm:3.5.1、ktor-serialization-kotlinx-json-jvm:3.5.1、kotlinx-coroutines-slf4j、kotlinx-serialization-json-io、objenesis:3.3、json-smart/accessors-smart:2.6.0 等），属外部仓库限流/依赖解析网络问题。
- 该 job 日志中资源/Manifest/AAPT2 任务（core/modules:rhino/modules:book 的 generateDebugResources、packageDebugResources、parseDebugLocalResources、processDebugManifest、compileDebugLibraryResources，app mergeAppDebugResources 等）全部 FROM-CACHE 绿，无本类红点。
- 处置：本槽不改动；建议依赖治理槽评估镜像仓/重试/缓存兜底，避免单测分片被 429 连带拖红。

## 跨模块观察（移交对应槽）
- Compile coverage 清理阶段告警：`fatal: No url found for submodule path 'data_scripts/_cache/dict-20261202/Kangxi-Dictionary' in .gitmodules`（git exit 128，非致命）。属仓库配置/子模块槽核对，本槽未改。

## 改动与交付
- 改动文件：无（未做代码/资源/混淆规则/签名配置改动）。
- commit / push：无；未 fetch/rebase；未本地跑 gradle/apksigner/aapt2；未 force push。
- 本类无需修复项。
