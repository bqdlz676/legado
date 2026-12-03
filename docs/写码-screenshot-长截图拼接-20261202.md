# 写码 · screenshot 长截图分段拼接序号与重叠判定 · 2026-12-02

## 交付

- ANCHOR-ACK：
  1. WB329 写码-screenshot-长截图分段拼接序号与重叠判定。
  2. 仓库 `/home/user/Doubao/chats/38458037797886210/落文`，目标目录 `app/src/main/java/io/legado/app/ui/screenshot/`。
  3. 首步 `cd 仓库 && python3 data_scripts/check-phase.py`，末行：`PHASE: A（A 段）｜必读 4 件齐=Y｜本段禁用件=docs/机制-子代理必读.md`。

- 结论：无等价实现，新立三件；既有件只读未改。
- 主件 `app/src/main/java/io/legado/app/ui/screenshot/ScreenshotStitchState.kt`（106 行）：段模型 `ScreenshotSegment`、拒绝原因码 `StitchRejectReason`、集中阈值 `ScreenshotStitchLimits` 与 sealed 出口族 `ScreenshotStitchDecision`；纯 Kotlin，不碰平台与视图类型。
- 主件 `app/src/main/java/io/legado/app/ui/screenshot/ScreenshotStitchPlanner.kt`（129 行）：纯函数裁决器，吃（段表、重叠像素），按确定序出 sealed 结论；不做 IO、不读图片、不就地改动入参。
- 单测 `app/src/test/java/io/legado/app/ui/screenshot/ScreenshotStitchPlannerTest.kt`（200 行，20 个 `@Test`）：主路径 + 六类边界逐条断言到原因码、顺序序列与合计高度；无 `@Ignore`、无空断言。
- 本报告 `docs/写码-screenshot-长截图拼接-20261202.md`（三节）。

### W19 撞车三查（符号名 → 近义名 → 目录列举）

- 符号名：`grep -rnE "ScreenshotStitch|StitchPlanner|StitchState|StitchDecision|ScreenshotSegment|StitchLimits" app/src core/src` 零命中。
- 近义名：`stitch / segment / scroll / 拼接 / 重叠像素` 全仓 `.kt` 扫描；core 命中均为批注楼层分段（`core/annotate/AnnotationMergeState.kt` 等）与 UI 测试重叠区，非长截图拼接。
- 目录列举：`ui/screenshot/` 目录此前不存在；`core/` 无 screenshot / stitch 域。

| 既有件 | 既有口径 | 本件口径 | 差异 / 裁决 |
|---|---|---|---|
| `core/src/main/java/io/legado/app/core/render/StitchBindingLayout.kt`（`StitchBindingLayout` / `StitchBindingOutcome` / `StitchSlot`） | 线装折帖切分、折缝位置与锁线针位的版式几何 | 长截图段序号连续性、重叠忽略与有效高度合计裁决 | 域不同（装订版式 vs 截图拼接），不等价，未改既有件 |
| `core/src/main/java/io/legado/app/core/annotate/AnnotationMergeState.kt`（`MergedAnnotationSegment`） | 批注同章同段合并与楼层折叠 | 截图段叠接顺序与高度校验 | 域不同（批注线程 vs 截图基建），不等价 |

### 阈值口径

规格切片无长截图总高上限条文（已 grep 「长截图 / 拼接 / 重叠像素 / 分段序号」规格目录，无命中）；`MAX_EFFECTIVE_HEIGHT = 1_000_000L` 为兜底取值，理由写进 `ScreenshotStitchLimits` KDoc，真实长图高度上限待规格 / 接线层回填并改单测夹具。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>` 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三件>` 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 顶层查重：派单所引 `check-top-level-dup.py`（`--files` / `--new-only`）在本仓 `data_scripts/` 未落盘；仓内可用类型副本闸 `check-type-duplicates.py` 扫描根为 `core/`，新件在 `app/ui` 不在扫描根。按声明名逐件 grep 全仓：`ScreenshotSegment` / `StitchRejectReason` / `ScreenshotStitchLimits` / `ScreenshotStitchDecision` / `ScreenshotStitchPlanner` 各仅声明一次，无同包 / 跨包顶层同名。
- 自查：三件无 `import android.*` / `androidx`、无 `@Ignore` 注解、无 `assertTrue(true)`、无 CJK 单字 Char 字面量、无 standalone object 内 companion；像素 / 高度用 `Int` 且判正，累计高度用 `Long` 防溢出。

## 未验证项与交接

- 未本地编译、未跑单测（禁本地编译；编译与单测真值只走云端 CI）。
- `MAX_EFFECTIVE_HEIGHT` 兜底取值 1,000,000 px 待真实长图规格回填；溢出护栏另含 Long 回绕逐步相加判负层（合计 < 0 即判溢出）。
- 本件只出拼接顺序与有效高度合计裁决；叠图绘制、像素重叠比对、位图落盘由后置接线层完成。
- 跨模块观察（交 B 段裁决）：`docs/待接-截图基建/` 的截图 job 后续若引入段高 / 重叠真实产品口径，需回填 `ScreenshotStitchLimits` 与本单测夹具。
