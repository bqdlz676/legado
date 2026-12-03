# 写码 · highlight 高亮底色/正文对比度校验与自动降档状态机（WB128）

> ANCHOR-ACK
> 1) 任务首行：WB128 写码-highlight-高亮底色与正文对比度校验与自动降档状态机，只新增纯 Kotlin 文件与单测。
> 2) 仓库：/home/user/Doubao/chats/38458037797886210/落文；必读 docs/机制-子代理必读-写码期.md；目标目录 app/src/main/java/io/legado/app/ui/highlight/。
> 3) 第一步命令：`cd /home/user/Doubao/chats/38458037797886210/落文 && python3 data_scripts/check-phase.py`，末行 `PHASE: A`。

## 交付

结论：新增高亮对比度校验 / 逐档降档纯函数状态机三件。W19 三查：`Contrast / 对比度 / WCAG` 在 app、core 主源码命中件均为字幕实测比接收、主题配色审计、毛玻璃参数求解等异域件（见冲突矩阵），highlight 包内无同域实现；近义名 `Luminance / 亮度 / 色档 / Palette / 降档 / Downgrade` 命中件为节点着色分配、组件色板等异域件；`ls app/src/main/java/io/legado/app/ui/highlight/` 无既有对比度校验件。非撞车止损，落码。

| 文件（绝对路径） | 物理行 | 作用 |
| --- | --- | --- |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightContrastState.kt | 218 | ARGB 颜色模型（四通道 + 打包整数）、色档模型、集中阈值（对比度下限 / 浮点容差 / 默认色档表）、四态 sealed（已达标 / 已降档 / 不可达 / 拒绝）+ 拒绝原因码 + Check 事件。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightContrastChecker.kt | 152 | 纯函数机：sRGB 相对亮度公式内联自算比值；请求档不达标按表逐档降档；末档仍不足进不可达并回报最大可达比值；越界 / 空表 / 同色 / 未知档显式拒绝；同输入幂等、结果确定、不依赖 hash 序；事件归约入口。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/test/java/io/legado/app/ui/highlight/HighlightContrastCheckerTest.kt | 314 | 22 个 @Test，覆盖派单清单全部主路径与边界分支。 |

- 测试数：22（≥16）；报告路径：本件 `docs/写码-highlight-对比度校验与降档-20261202.md`（主路径未被占用，未切换备用名）。
- 职责数 R（W20b 自报）：状态件 R = 公开类型 5（颜色模型 / 色档 / 阈值对象 / 拒绝枚举 / 状态与事件两 sealed）+ sealed 分支 5（状态 4 + 事件 1）；机件 R = 公开入口 2（evaluate / reduce）+ 关键私有不变量 1（达标判定与公式链）。脚本估 R：state 6 / checker 2 / test 1；三件均 IN-BAND，有效行未超本档上限 ×1.10，无需拆件说明。

### 阈值锚定（W21）

- 正文对比度下限 4.5:1：规格无条目。已 grep `docs/落文-规格切片/` 01–27 各片与 `docs/契约-设计token.json`，均未单列高亮正文对比度条文。兜底取 WCAG 2.1 SC 1.4.3 正文文本 ≥4.5:1 通行口径；同仓先例 `app/src/main/java/io/legado/app/ui/video/SubtitleStyleState.kt:41` 字幕对比比兜底同口径。待真机高亮样本复核后可按规格条目回填锚点。
- 浮点容差 `RATIO_EPSILON = 1e-9`：比较口径 `ratio >= threshold - EPS`，余量方向与 `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:151` 一致。
- 默认色档表键名回源既有 `HighlightMark.kt` 枚举（只读引用，未改枚举）：`:23` text-accent、`:26` brand-gold、`:29` brand-copper、`:32` text-secondary、`:35` text-tertiary；ARGB 只读回查冻结 token `app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:39`（TEXT_ACCENT）、`:42`（BRAND_GOLD）、`:45`（BRAND_COPPER）、`:33`（TEXT_SECONDARY）、`:36`（TEXT_TERTIARY）；本件不派生新色，token 调整须同步本表。

### 冲突矩阵（W22，同包既有件只读未改）

| 既有件路径 | 既有职责 | 本件口径 | 差异 / 建议裁决 |
| --- | --- | --- | --- |
| app/.../highlight/HighlightTagBinding.kt | 高亮↔标签↔笔记绑定、复用冲突裁决 | 不读写绑定关系，只消费色档键名做候选档 | 无重叠；绑定裁决仍归绑定机。 |
| app/.../highlight/HighlightStatsAggregator.kt | 按色档 / 标签聚合条数与字符数、总量守恒 | 不做汇总计数，只判前景与底色档对比 | 无重叠；统计聚合仍归聚合器。 |
| app/.../highlight/HighlightUndoMachine.kt | 删除撤销 / 重做栈、栈满与过期淘汰 | 无栈、无历史记录、不产出撤销动作 | 无重叠；撤销链路仍归撤销机。 |
| core/.../theme/ContrastAudit.kt | 主题五角色配色审计，底色不动、沿前景明度轴给返修建议 | 前景固定，沿底色档表逐档降档；不可达回报最大可达比值 | 邻近：WCAG 相对亮度 / 比值公式两边各内联一份；建议 B 段裁决是否下沉公共纯函数，避免双公式漂移。 |
| app/.../video/SubtitleStyleMachine.kt | 接收接线层实测对比比做达标 / 不足裁决 | 本件自算 sRGB 相对亮度与比值，不依赖外部实测值 | 无重叠；字幕实测链路仍归字幕机。 |
| app/.../highlight/HighlightMark.kt | 五档标记定义、互斥优先级与色 token 名 | 仅只读引用其 colorToken 键名装配默认表 | 无重叠；档位定义仍归 HighlightMark。 |

### 口径备忘

- 四态均带原因 / 留痕：`Satisfied` 带比值与命中档；`Downgraded` 带原档、生效档、下移档数与比值；`Unreachable` 带最大可达比值、最佳档与已试档清单；`Rejected` 带原因码与人读明细，禁 null 兜底、禁静默换色。
- 拒绝四分支：`COLOR_OUT_OF_RANGE`（通道越界 0..255）、`EMPTY_TIER_TABLE`（色档表空）、`SAME_COLOR`（前景与请求档底色相同）、`TIER_KEY_NOT_FOUND`（请求档键不在表内）。
- 确定性：档位遍历只按传入表列表次序；并列最高比值取表内先出现者；同输入两次调用逐字段相等；入参列表不被修改。
- alpha 不参与亮度合成，按不透明底色口径计算；半透明高亮底叠合归视觉层另单。

## 自检

机检末行原文（未改写、未概括）：

```
KOTLIN-LINT: PASS（3 个文件）
✓ core 纯净：812 个 .kt 无平台/androidx 与 ui 反向依赖
LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）
```

- 逐件预算输出：`HighlightContrastState.kt standard R=6 有效=79 物理=218 注释密度=141% 溢出=0.15× IN-BAND`；`HighlightContrastChecker.kt light R=2 有效=104 物理=152 注释密度=35% 溢出=0.33× IN-BAND`；`HighlightContrastCheckerTest.kt test R=1 有效=224 物理=314 注释密度=10% 溢出=0.53× IN-BAND`。
- 新件 import：主件仅 `kotlin.math.max/min/pow`，测试侧仅 `org.junit.*`；无 `android.*` / `androidx.*` / `io.legado.app.ui.*` 反向依赖；同包类型直接引用未 import。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 禁跑 gradle）；编译与单测红绿只由云端 C/B 段判，断言已按主路径 + 边界分支写全。
- 夹具比值为 Python 参考实现按同口径公式预演锁定（W23 参考实现预验），仅用于断言容差取值，不作编译 / 单测通过证据。
- 本件未接 ViewModel、渲染跨度层与持久化；`evaluate` / `reduce` 入口留待 B 段接线。
- 半透明高亮底色与前景的叠合对比未做；若产品要求按 alpha 叠合后等效色判对比，归视觉层另单扩分支。
- WCAG 公式与 `ContrastAudit.kt` 现存双份内联实现，是否下沉 core 公共纯函数，交 B 段或调度层裁决。
- 未做 git 写操作；同包既有件零改动；另槽在飞件未触碰。
