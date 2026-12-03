# 写码 · highlight 高亮色阶混合与透明度叠算状态机（WB261）

> ANCHOR-ACK
> 1) 任务首行：WB261 写码-highlight-高亮色阶混合与透明度叠算（新增纯 Kotlin 状态机 + 单测）。
> 2) 仓库：/home/user/Doubao/chats/38458037797886210/落文；必读 docs/机制-子代理必读-写码期.md；目标目录 app/src/main/java/io/legado/app/ui/highlight/。
> 3) 第一步命令：`cd /home/user/Doubao/chats/38458037797886210/落文 && python3 data_scripts/check-phase.py`，末行 `PHASE: A`。

## 交付

结论：新增透明度乘性叠算与色阶归并纯函数状态机三件。W19 三查：① `grep -rn "Blend\|Alpha\|Color\|色阶\|叠加" app/src/main/java/io/legado/app/ui/highlight` 命中件均为对比度校验、色 token 选择器、选区与归组，无透明度叠算；② 逐件读正文：`HighlightContrastState.kt:12/:21` 明示「半透明叠合归视觉层另单，本件不碰」，`HighlightBulkRecolor.kt` 只做批量落档与撤销记录，`HighlightSpanResolver.kt` 只做区间命中裁决；全仓 grep `1-(1-` / 乘性叠 / 透明度叠 零命中；③ 既有件无等价实现，不落止损，按派单落码。

| 文件（绝对路径） | 物理行 | 作用 |
| --- | --- | --- |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightBlendState.kt | 146 | 叠合层模型、五类拒绝原因码、三态 sealed（未饱和 Composite / 饱和 Saturated / Rejected）、Blend 事件、集中阈值与冻结五档表。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightBlendCalculator.kt | 118 | 纯函数归约器：逐层校验、乘性叠合 `1 − ∏(1 − aᵢ)`、饱和判定、生效档按 rank→透明度→输入下标确定序归并，幂等无副作用。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/test/java/io/legado/app/ui/highlight/HighlightBlendCalculatorTest.kt | 252 | 23 个 @Test，覆盖六类边界与主路径：空集、超上限、负透明度、越上界、未知档、饱和、优先级 / 并列归并、幂等重放、档表对齐冻结五档。 |

- 测试数：23（≥16）；报告路径：本件 `docs/写码-highlight-色阶混合-20261202.md`。
- 职责数 R（W20b）：状态件 R = 公开类型 5（层模型 / 拒绝枚举 / 状态密封 / 事件密封 / 阈值对象 + 档登记项）+ sealed 分支 4（Composite / Saturated / Rejected / Blend）；机件 R = 公开入口 1（blend）+ 关键私有不变量 2（逐条校验序、确定序打破并列）。脚本估 R：state 4 / calculator 1 / test 1；三件均 IN-BAND，有效行未超本档上限 ×1.10，无需拆件说明。
- 六类语义边界（写进 KDoc，禁 null、禁静默降级）：透明度越出 [0,1]、层数为零、层数超上限、色阶档未知走 `Rejected` 对应原因码；负透明度单列 `OPACITY_NEGATIVE`；透明度叠合饱和到 1 走确定序 `Saturated` 态（合成不透明度记 1.0，不额外夹取）。

### 阈值锚定（W21）

- 叠合层数上限 `MAX_BLEND_LAYERS = 12`：锚既有归组件登记值 `core/src/main/java/io/legado/app/core/annotate/HighlightLayerGrouping.kt:38` `DEFAULT_MAX_LAYERS = 12`；口径差异：归组件超限按跨度裁留并留记录，本件超限整批拒绝、不裁切。WB118 登记的画板两层上限（待裁）属 core.ink 画板域（见 `docs/写码-ink-图层层级与透明度-20261202.md:15`），不锚本件。
- 饱和容差 `OPAQUE_EPSILON = 1e-9`：兜底。规格切片未给高亮饱和判定容差；对齐既有对比度容差口径 `app/src/main/java/io/legado/app/ui/highlight/HighlightContrastState.kt:93` `RATIO_EPSILON = 1e-9`，避免尾差把 1.0 误判成未饱和。
- 冻结五档键：取自 `HighlightMark.kt:23` text-accent、`:26` brand-gold、`:29` brand-copper、`:32` text-secondary、`:35` text-tertiary；本件不自造色值键，token 调整须同步 `TIER_TABLE`。

### 冲突矩阵（W22，同包既有件只读未改）

| 既有件路径 | 既有职责 | 本件口径 | 差异 / 建议裁决 |
| --- | --- | --- | --- |
| app/.../highlight/HighlightSpanResolver.kt | 选区 / 区间命中、重叠相邻包含、跨段落裁决 | 不解析区间、不定命中范围，只消费外层喂入的各层透明度与档键 | 无重叠；区间解析仍归 SpanResolver，B 段接线时由其产出叠合输入。 |
| core/.../annotate/HighlightLayerGrouping.kt | 标记层归组、同位置叠合先后、超限裁留与合并记录 | 不分组、不定显隐层次序；只在给定层集上算合成不透明度与生效档 | 邻近域：层数上限锚其 :38；归组结果 → 本件叠算的接线次序由 B 段对账，避免两套层级口径分叉。 |
| app/.../highlight/CrossPageOffsetResolver.kt、CrossPageOffsetState.kt | 跨页高亮偏移解析与状态回查 | 不碰跨页偏移与段落边界 | 无重叠；跨页定位仍归 CrossPageOffsetResolver。 |
| app/.../ui/book/read/page/PdfPagePosition.kt、PdfZoom.kt、PdfZoomRenderer.kt | PDF 页内定位、缩放与渲染 | 不引用任何 PDF 定位 / 缩放符号 | 无重叠；PDF 域独立。 |
| app/.../highlight/HighlightContrastState.kt、HighlightContrastChecker.kt | 前景 / 底色 WCAG 对比度与逐档降档；明示不碰半透明叠合 | 只算叠合透明度与生效档，不算对比度、不做降档 | 邻近：两件消费同一冻结五档表；对比度校验仍归 Contrast 件，叠合后底色再送其校验。 |
| app/.../card/CardElevationStacker.kt | 卡片圆角逐层内缩、阴影强度乘性衰减 | 不做圆角 / 阴影衰减；乘性口径仅用于不透明度 | 异域：叠放几何归 card 域，不共用衰减系数。 |

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>` 末行原文：`KOTLIN-LINT: PASS（3 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）末行原文：`✓ core 纯净：988 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三件>` 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- 顶层查重 `--files` 末行原文：`TOP-LEVEL-DUP: PASS`
- 顶层查重 `--new-only` 末行原文：`TOP-LEVEL-DUP: PASS`
- 禁令自查：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.book.*`；无 `@Ignore`；无 `assertTrue(true)`；未跑编译、未跑单测、未做 git 写操作。
- `git status --porcelain` 一次：本件新增三件均为未跟踪 `??`；工作区两条 `M`（`data_scripts/gen-acceptance-cards.py`、`docs/当前状态.md`）与另一槽 `ReplaceGroupFold*` 非本件所改，本件未改动任何既有跟踪件。

## 未验证项与交接

- 编译与单测未执行（A 段禁本地编译 / 禁跑单测）；23 个 @Test 的红绿只认云端 CI，待 C 段编译闸、C2 单测闸核验。
- 乘性叠合夹具值为手算预演（W23 参考实现预验），未据此声称测试通过；B 段若 CI 报尾差，先核 `OPAQUE_EPSILON` 口径。
- 生效档归并规则（rank → 透明度 → 输入下标）为本件中立规则；若产品要求「叠合后取最低 / 最高优先级档」另有口径，由调度层裁决后改本件归并键，测试同步补分支。
- 区间解析 → 层归组 → 本件叠算的接线链路未建；本件只出叠合结果与生效档，视图着色、持久化归外层另单。
- `TIER_TABLE` 与 `HighlightMark.colorToken` 的一致性目前由测试 `tier table aligns with frozen five mark tokens` 守护；后续新增档位须两处同步。
