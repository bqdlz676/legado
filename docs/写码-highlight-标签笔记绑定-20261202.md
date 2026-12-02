# 写码 · highlight 标签笔记绑定状态机（WB72）

> ANCHOR-ACK
> 1) 任务首行：WB72 写码-highlight-高亮标签与笔记绑定状态机，只新增纯 Kotlin 文件与单测。
> 2) 仓库：/home/user/Doubao/chats/38458037797886210/落文；必读 docs/机制-子代理必读-写码期.md；目标目录 app/src/main/java/io/legado/app/ui/highlight/。
> 3) 第一步命令：`cd /home/user/Doubao/chats/38458037797886210/落文 && python3 data_scripts/check-phase.py`，末行 `PHASE: A`。

## 交付

结论：新增高亮标签与笔记绑定纯函数状态机三件，W19 三查未命中同义既有实现（`HighlightTag`/`TagBind`/`笔记绑定`/`NoteBind` 在 app、core 主源码零命中），非撞车止损。

| 文件（绝对路径） | 物理行 | 作用 |
| --- | --- | --- |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightTagBindState.kt | 122 | 绑定模型（高亮 id、标签集、可空笔记 id）+ 四态 sealed（已绑定 / 已解绑 / 冲突 / 拒绝）+ 四类事件。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/main/java/io/legado/app/ui/highlight/HighlightTagBinding.kt | 234 | 纯函数机：绑定 / 解绑 / 挂摘笔记、去空白比对、重复绑定幂等、跨高亮复用冲突回报、上限与空壳拒绝、字典序稳定输出、同输入幂等。 |
| /home/user/Doubao/chats/38458037797886210/落文/app/src/test/java/io/legado/app/ui/highlight/HighlightTagBindingTest.kt | 334 | 25 个 @Test，覆盖派单清单全部主路径与边界分支。 |

- 测试数：25（≥16）；报告路径：本件 `docs/写码-highlight-标签笔记绑定-20261202.md`（主路径未被占用，未切换备用名）。
- 职责数 R（W20b）：机件公开入口 7（empty/apply/bind/addTag/unbindTag/attachNote/detachNote）+ sealed 分支 4 + 关键私有不变量 3（settleRemoval/upsertRecord/snapshot）；状态件为模型 + 4 sealed 分支。档位建议以 `check-line-budget.py` 输出为准，三件均 IN-BAND。

### 阈值锚定（W21）

- `MAX_TAGS_PER_HIGHLIGHT = 6`：兜底取值。已 grep `docs/落文-规格切片/` 全部切片与 `docs/落文-规矩总纲.md`，规格未单列单条高亮的标签条数上限（命中的「标签」均为地图关系标签 / 卡片来源标签 / 3D 纹理标签，非高亮归类标签）。兜底理由：6 覆盖重点 / 人物 / 出处 / 伏笔等常用并列归类量级，超出整次绑定拒绝，防止单条高亮标签膨胀拖垮面板平铺与检索过滤；若 B 段规格补条目，按规格回填本常量。

### 冲突矩阵（W22，同包既有件只读未改）

| 既有件路径 | 既有职责 | 本件口径 | 差异 / 建议裁决 |
| --- | --- | --- | --- |
| app/.../highlight/HighlightMark.kt | 五档标记档位、两两互斥与重叠优先级、色 token 名 | 只裁决高亮↔标签↔笔记的绑定关系，不碰档位与色号 | 无重叠；着色档位仍归 HighlightMark。 |
| app/.../highlight/SelectionHandleMachine.kt、SelectionHandleState.kt | 选区两端手柄拖动、端点越界交换 | 不读选区区间偏移，不碰手势 | 无重叠；选区调整仍归手柄机。 |
| app/.../highlight/HighlightHitResolver.kt、HighlightHitState.kt | 跨章检索命中定位与片段摘要 | 不产出命中区间与摘要 | 无重叠；检索定位仍归命中解析器。 |
| app/.../highlight/HighlightRuleTransferMachine.kt、HighlightRuleTransferState.kt | 规则导入逐条校验、重名合并与导出令牌 | 不做规则迁移校验与摘要令牌 | 无重叠；规则链路仍归迁移机。 |
| app/.../highlight/HighlightSpanResolver.kt | 渲染跨度解析 | 不参与排版跨度计算 | 无重叠。 |
| app/.../highlight/HighlightGroupManageDialog.kt、edit/ | 面板 / 编辑对话框视图 | 纯逻辑，零视图依赖 | 无重叠；接线由 B 段接对话框。 |
| core/src/main/java/io/legado/app/core/annotate/AnnotationListState.kt 等 | 批注列表分组 / 线程 / 显隐过滤 | 只管单条高亮的标签与笔记绑定裁决，不碰批注列表组织 | 无重叠；列表归 annotate 域。 |

### 口径备忘

- 跨高亮复用：标签已挂在别的高亮上时进 `Conflict`，附复用清单（标签名 + 持有者高亮 id 字典序），既有快照原样不动、不静默允许；原高亮上的标签继续可用。
- `TagBindRejectReason.DUPLICATE_TAG`：本机器将同一高亮重复绑同一标签归一为幂等空转（不重复入集）；该枚举分支保留给需要严格判重报错的前端口径，当前不由机器抛出。
- 拒绝四分支：空白标签名（`addTag` 路径）、重复绑定（保留分支）、超上限、空壳（标签与笔记皆空 / 标识为空）。

## 自检

机检末行原文（未改写、未概括）：

```
KOTLIN-LINT: PASS（3 个文件）
✓ core 纯净：728 个 .kt 无平台/androidx 与 ui 反向依赖
LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）
```

- 逐件预算输出：`HighlightTagBindState.kt heavy R=8 有效=51 物理=122`；`HighlightTagBinding.kt standard R=7 有效=158 物理=234`；`HighlightTagBindingTest.kt test R=1 有效=257 物理=334`。
- 新件 import 仅测试侧 `org.junit.*`；主件零 import；无 `android.*` / `androidx.*` / `io.legado.app.ui.*` 反向依赖（同包类型直接引用）。

## 未验证项与交接

- 未本地编译、未跑单测（A 段禁本地编译 / 禁跑 gradle）；编译与单测红绿只由云端 C/B 段判，本件断言落点已按主路径 + 边界分支写全。
- `MAX_TAGS_PER_HIGHLIGHT = 6` 为兜底值，规格无条目；若后续规格切片补标签条数上限，需回填本常量并补边界测试。
- 跨高亮复用当前策略为「默认排他，复用即冲突回报」；若产品口径改为「允许复用 + 仅提示」，策略开关与裁决归 B 段 / 调度层定夺，本件 Conflict 分支已保留清单输出面。
- 本件未接 ViewModel / 对话框 / 持久化；事件分发入口 `HighlightTagBinding.apply` 留待 B 段接线。
- 未做 git 写操作；同包既有件零改动；另槽在飞的 SelectionHandle 两件非本单产物，未触碰。
