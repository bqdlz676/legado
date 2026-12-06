# 写码-W643 批单 · 音频语音二次补强：朗读进度桥 / 音效触发规则 / 断点记忆（2026-12-07）

## 一、交付（12 main + 3 test，全新建；未改删既有件，未动 core/audio/ttsplan）

- 根路径 `core/src/main/java/io/legado/app/core/audiobridge/`；进度桥 `progress/`：`ProgressSegment.kt`（章句偏移坐标件）、`BridgeProgress.kt`（进度快照，fraction 钳 [0,1]）、`ProgressVerdict.kt`（跳转/空队列/拒绝结论族）、`ProgressBridge.kt`（句号段号换算、跨句跳转、越界钳制留痕、空队列 0 进度）。
- 音效规则 `cue/`：`CueKind.kt`（翻页/章节切换/达标枚举）、`CueEvent.kt`（类别+锚点 refId+时间戳入参件）、`CueVerdict.kt`（放行/去重/冷却/停用/拒绝族）、`CueTrigger.kt`（开关与冷却档、同事件去重、冷却只用入参 nowMs）。
- 断点记忆 `resume/`：`ResumeMark.kt`（书章句偏移+时间戳入参件）、`ResumeVerdict.kt`（保存/恢复/回退/空态/拒绝族）、`ResumeStore.kt`（按书号独立映射，同书覆盖）、`ResumeArchive.kt`（结构核验、失效逐级回退留痕、多书独立）。
- 单测 `core/src/test/java/io/legado/app/core/audiobridge/`：`ProgressTest.kt` 27 断言、`CueTest.kt` 20、`ResumeTest.kt` 30。

## 二、自检

- `kotlin-syntax-lint.py` 传 15 个新文件，末行：`KOTLIN-LINT: PASS（15 个文件）`。
- 违禁词 0 命中：android/androidx/java.io/java.time/kotlinx/coroutines/Random/System.currentTimeMillis/println/日志。
- 断言 progress 27、cue 20、resume 30，三包均 ≥11；无 `@Ignore`、无空断言；测试仅 `org.junit.Test` + `Assert.*`。
- main 纯 JVM，时间戳全入参，不读钟/网/文件/设备；三包 main 互不 import。

## 三、边界口径与交接

- 进度桥：空队列 0.0 空态；单段记满；越界左右钳首尾句；坐标未命中拒绝不猜段。
- 音效：去重先于冷却；跨类别不共享冷却；负冷却被拒且旧档保留；非法时间戳拒绝。
- 断点：章/句/偏移逐级钳制并留痕；空结构表标注缺失；空章落句首占位；同书覆盖。
- 二阶：按 verdict 分支渲染进度条/压音效/回退提示；三阶：新增类别只扩 `CueKind` 与默认冷却表。

## 四、DUP 同名符号隔离

- `ProgressSnapshot` 既有 `io.legado.app.core.host.progressrepair.detect.ProgressSnapshot`；本批改名 `BridgeProgress`（`…audiobridge.progress.BridgeProgress`）。
- `TtsProgress` 既有 `io.legado.app.core.port.WiringPortContracts.TtsProgress`；`ReadingProgress` 既有 `…health.LibraryHealthScan.ReadingProgress`、`…host.progressguard.ProgressGuardModel.ReadingProgress`；本批均避开未用。

## RECEIPT / CI / OUT

- RECEIPT：W643 | 新建 15 | 测试 77 断言 | 判废 0 | 对照组 0
- CI：禁本地编译，未跑 gradlew/gradle/javac/kotlinc；单测未执行，真值留云端 CI。
- OUT：12 main + 3 test 路径见第一节；批单 `docs/写码-W643-批单-audiobridge-20261206.md`。
