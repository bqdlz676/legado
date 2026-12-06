规格：C2R2/C2R3/C2R4/C2R5/C2R7/C2R8 六条工具页重写自报降级，按旧实现口径逐条补回；仅改 dict / replace / autoTask / file 四域及其共享 Compose 组件；本地禁止编译，静态写码 + 云端 CI 验收。
选型：全原生 Compose 自绘（DialogFragment 壳 + ComposeView 既有口径不变），不新增 Material / appcompat / XML / ViewBinding / DialogFragment 旧栈；口令编解码复用既有 `SourceSharePassphrase`，全屏编辑复用既有 `CodeEditActivity` / `CodeTextTransfer` 口径。
验收：逐条 grep 回证见下表；未删测试、未改既有断言（含 PredictiveBackTest 的 pattern 回传字面量、AutoTaskEditActivitySourceTest 的六字段枚举与回写分支、AutoTaskImportContractTest 的标题/无 toolBar 约束）；编译与 L2 行为验证留待云端 CI。

# 修复-C2R · 六条降级补回（C2R2 / C2R3 / C2R4 / C2R5 / C2R7 / C2R8）

> 单子范围：`docs/问题清单.md:117-124` C2R 段第 2/3/4/5/7/8 条；缺口依据 `docs/验收-工具页-重写.md` §9.2（331-348 行）。
> 已收口不在本单：C2R1（词典图片，`aaae564`）、C2R6（最近运行时间列，见 `docs/验收-复核-C2R6.md`）。
> 基线：仓库当前工作区；文件域：`ui/dict/**`、`ui/replace/**`、`ui/autoTask/**`、`ui/components/**`（共享组件）。
> 约束执行：未跑 gradle / kotlinc / javac；未触碰 file 域既有行为；未新增旧栈；未删除或改写任何既有测试断言。

## 1. 逐条：旧实现 → 新实现 → 验收

| 编号 | 旧实现（重写前 `e012b36^`） | 新实现（本次落点） | 验收回证（grep） |
|---|---|---|---|
| C2R2 规则按钮组（二次取词） | 旧 `DictDialog` 经 `TextViewTagHandler` 解析词条 HTML 内嵌 `<button>名称@onclick:脚本</button>`，渲染为可点 span；单击回调 `viewModel.onButtonClick(dictRule, "button $name", click)`，由当前词典规则 `buttonClick` 执行二次取词/跳转；图片单击同理走 `onButtonClick(rule, "image", click)`。 | `DictRichParser` 增按钮标记解析：`<button>…</button>` 切 `@onclick:` 两段，缺段/空段回落纯文本；`DictRichBlock.Button(label, name, click)` 入富文本序列；渲染为墨金贴片 `DictRichButton`，单击经 `DictRichContent.onButtonClick` 回传 `("button $name", click)`，接线到 `viewModel.onButtonClick`。 | `DictRichContent.kt:92` `data class Button`；`:203 toButtonBlock`；`:262 onButtonClick`；`:561 DictRichButton`；`DictDialog.kt:263 onButtonClick = { block -> onImageClick("button ${block.name}", block.click) }` |
| C2R3 规则/替换导出口令（export token） | 旧导出结果框在远程直链（`url.isAbsUrl()`）时挂 `sourceSharePassphraseButton(LayoutInflater, url, SourceSharePassphrase.Type.*)`：可编码则按类型签发口令并复制，不可编码回落提示；类型口径 词典=`DICT_RULE`、替换=`REPLACE_RULE`、自动任务=`AUTO_TASK`。 | 三域 Activity 导出回调不再只复制链接，改为挂 Compose `ExportResultDialog`：展示地址、规则注释（远程取 `DirectLinkUpload.getSummary()`）、复制链接；远程且 `SourceSharePassphrase.canEncode(url)` 时出「口令」按钮，`encode(url, type, expiryDays = DirectLinkUpload.getExpiryDate())` 后复制并 toast；不可编码回落 `source_passphrase_unsuitable`。口令编码/解码仍走既有 `SourceSharePassphrase`，未回流旧 `SourceSharePassphraseDialog` 扩展。 | `components/ExportResultDialog.kt`（地址 + 复制 + 口令入口）；`DictRuleActivity.kt:98` `Type.DICT_RULE`、`ReplaceRuleActivity.kt:123` `Type.REPLACE_RULE`、`AutoTaskActivity.kt:107` `Type.AUTO_TASK`；三域 `passphraseShare(...)` 均先 `canEncode` 兜底再 `encode(...)` |
| C2R4 导入 JSON 可编辑合并 | 旧导入弹窗单条「打开」走 `CodeDialog(disableEdit = false)`：草稿 JSON 就地编辑，保存反序列化回实体并经校验替换对应条目；解析/校验失败留在弹窗内不落库。 | `ImportAutoTaskDialog` 行内「编辑」入口打开 Compose `JsonEditDialog`：草稿由 `GSON.toJson(task)` 播种，多行编辑；保存 `GSON.fromJsonObject<AutoTaskRule>(code).getOrNull()` 解析，失败置错误文案；成功交 `ImportAutoTaskViewModel.updateTaskAt(index, parsed)` 校验替换，校验失败由 VM 置 `error` 并留弹窗。整份贴入导入路径不变。 | `ImportAutoTaskDialog.kt:107` `JsonEditDialog(...)`；`:111 fromJsonObject<AutoTaskRule>`；`:113 updateTaskAt(index, parsed)`；`:253 JsonEditDialog`；VM `updateTaskAt` 保留 `validateImportedTask` 与单防重入口径（`ImportAutoTaskViewModel.kt:108`） |
| C2R5 正则辅助键盘（元字符面板） | 旧 `ReplaceEditActivity` 挂 `KeyboardToolPop`：读取 `keyboardAssistsDao.flowByType(0)` 辅助键，点按 `sendText(value)` 插入焦点输入框；弹头上另有撤销/重做与正则帮助动作。 | 替换编辑页增 `AssistKeyRow`：VM 订阅 type-0 辅助键流入 `state.assists`；芯片条横向排列辅助键，点按 `insertAssist(value)` 写入正则模式字段；空集不渲染面板。帮助动作沿用编辑页既有「帮助」工具位。 | `ReplaceEditViewModel.kt:57 flowByType(0)`；`:67 insertAssist`；`ReplaceEditScreen.kt:108-109` `state.assists.isNotEmpty()` → `AssistKeyRow`；`:261 AssistKeyRow` |
| C2R7 列表拖拽排序 | 旧词典/替换列表 `ItemTouchHelper` 长按拖拽，`onMove` 解析起终点邻接后调 `viewModel.move(ruleId, targetId, after, onFinally)`，`moveRelativeTo` 重排后按新顺序回写排序字段；自动任务旧壳为上移/下移菜单，同口径落 `AutoTask.reorder`。 | 三域列表接回长按拖拽：共享 `DragReorderState` + `Modifier.dragSortRow`（`detectDragGesturesAfterLongPress`，越半行高按方向步进邻接）；Screen 解析邻接条目后调 VM `moveTo(id, targetId, after)`。替换/词典重排后按新顺序回写 `order` / `sortNumber`；自动任务经 `AutoTask.reorder` 回写 `customOrder` 并刷新调度。既有上移/下移按钮保留。 | `components/DragSort.kt`（状态 + 手势修饰符）；`ReplaceRuleScreen.kt:388` / `DictRuleScreen.kt:239` / `AutoTaskScreen.kt:298` `dragSortRow(...)`；VM `moveTo`：`ReplaceRuleListViewModel.kt`、`DictRuleListViewModel.kt:146`、`AutoTaskListViewModel.kt:129` |
| C2R8 长文本字段全屏编辑 | 旧编辑页各代码字段可独立进 `CodeEditActivity` 全屏编辑：回传 `text` / `textFile`（超长走缓存文件避开 Bundle 上限），`cursorPosition` 定位；替换域可全屏字段为 匹配模式/替换文本/范围筛选/排除范围；自动任务域为 脚本/响应头/JS 库/登录 URL/登录 UI/登录校验 JS。 | 替换域增 `ReplaceField` 枚举与逐字段路由：四个长文本字段标签右侧出「全屏」入口，`openFullEdit(field)` 取字段现值、按字段标题启动全屏编辑器，回传按字段回写；自动任务域 Activity 六字段回写分支已预留，本次在六个长文本字段标签右侧补出「全屏」入口（`AutoTaskField.SCRIPT/HEADER/JSLIB/LOGIN_URL/LOGIN_UI/LOGIN_CHECK_JS`）。超长草稿 `textFile` 传输口径保留。 | `ReplaceEditScreen.kt` `enum ReplaceField`；四字段 `trailing = { FullEditAction { onFullEdit(ReplaceField.*) } }`；`ReplaceEditActivity.kt:91 applyField` / `:99 fieldValue` / `:106 fieldTitle`；`AutoTaskEditScreen.kt:117/126/133/144/151/158` 六字段 `FullEditAction`；`AutoTaskEditActivity.kt` 六分支回写字面量保留 |

## 2. 改动文件绝对路径清单

新增：

- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/components/DragSort.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/components/ExportResultDialog.kt`

修改：

- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/dict/DictDialog.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/dict/DictRichContent.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/dict/rule/DictRuleActivity.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/dict/rule/DictRuleListViewModel.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/dict/rule/DictRuleScreen.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/ReplaceRuleActivity.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/ReplaceRuleListViewModel.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/ReplaceRuleScreen.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditActivity.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditScreen.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditViewModel.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/autoTask/AutoTaskActivity.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/autoTask/AutoTaskEditScreen.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/autoTask/AutoTaskListViewModel.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/autoTask/AutoTaskScreen.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt`
- `/home/user/Doubao/chats/38458173102276866/落文/app/src/main/java/io/legado/app/ui/components/ToolScaffold.kt`

## 3. 完成状态（禁虚报）

| 编号 | 状态 | 说明 |
|---|---|---|
| C2R2 | ✅ 补回完成（静态） | HTML 按钮解析 + 贴片渲染 + `button $name` 回调接线；待云端 CI 编译与 L2 取词脚本回归。 |
| C2R3 | ✅ 补回完成（静态） | 三域导出结果弹窗 + 远程直链口令签发/复制/兜底；口令编解码复用既有 `SourceSharePassphrase`。 |
| C2R4 | ✅ 补回完成（静态） | 单条草稿 JSON 可编辑合并，解析/校验失败不落库；整份贴入导入路径未动。 |
| C2R5 | ✅ 补回完成（静态） | type-0 辅助键面板接回，点按写入正则模式字段；见 §4 保留差异。 |
| C2R7 | ✅ 补回完成（静态） | 三域长按拖拽排序接回，邻接解析 + 落库回写；上移/下移按钮保留。 |
| C2R8 | ✅ 补回完成（静态） | 替换四字段、自动任务六字段独立全屏编辑入口补出；`textFile` 超长传输口径保留。 |

## 4. 保留差异与边界（非降级占位，口径说明）

- **C2R5 插入位置**：旧 `KeyboardToolPop` 挂软键盘上方、跟随当前焦点输入框插入；Compose 壳内辅助键条固定在正则模式字段上方，点按追加到模式字段末尾。BasicTextField 的光标选择区未经 `ToolTextField` 外曝，「跟随焦点字段在光标处插入」的等价能力本次未做；辅助键数据源（type-0 键表）、插入动作口径与旧链一致。旧弹头上的撤销/重做按钮依赖 `EditText` undo/redo，Compose `BasicTextField` 无等价 API，未带回；正则帮助由编辑页既有「帮助」工具位承担。
- **C2R7 拖拽手感**：长按起拖、越过半行高步进一个邻接条目；未做拖拽中的行位偏移/高亮动画（旧栈 `ItemTouchHelper` 的 elevation 反馈），顺序语义与落库口径对齐旧实现。
- **C2R4 范围**：可编辑合并仅覆盖自动任务导入弹窗（四域内唯一被重写为只读 Sheet 的导入路径）；词典/替换规则导入弹窗在 association 域，属 C5 单范围，本单未触碰。
- **未带回旧栈**：未复用旧 `sourceSharePassphraseButton` 扩展、未回流旧 `CodeDialog` / `KeyboardToolPop` 旧壳；新增代码全部 Compose 自绘。
- **测试约束**：既有测试断言保持原样。`PredictiveBackTest` 要求替换编辑回传保留 `viewModel.update { rule -> rule.copy(pattern = text) }` 字面量，本次 PATTERN 分支保留该写法，其余字段走 `applyField` 路由；`AutoTaskEditActivitySourceTest` 六字段枚举与回写分支、`AutoTaskImportContractTest` 标题与无 `binding.toolBar` 约束均未破坏。

## 5.1 云端 CI 首轮编译修正记录（静态自检，未本地编译）

- 三屏拖拽步进回调（`AutoTaskScreen` / `DictRuleScreen` / `ReplaceRuleScreen`）：去掉 `return@onDragStep` 标签与 `after =` 命名参数，改为 `if (neighbor != null) onMoveTo(id, neighbor.id, direction > 0)` 位置传参；`DragSort.kt` 本体签名未动。
- `ImportAutoTaskDialog`：补 `import io.legado.app.utils.fromJsonObject`（Gson 扩展入口，与 `ImportAutoTaskViewModel` 同一口径）；`onSave` 去掉 `return@JsonEditDialog` 标签，改为 if/else 直接返回布尔。
- `ExportResultDialog`：补 `import androidx.compose.foundation.layout.padding`。

## 5. 闸门声明

- 本地未执行任何编译（无 gradle / kotlinc / javac）；静态写码完成，编译与 L2 行为验证以云端 CI 为准。
- 本单未删测试、未改断言、未把还原功能做成占位/空实现；四域之外文件未改（共享组件 `ToolScaffold` 仅为 `ToolTextField` 增可选 `trailing` 槽位，默认 null，既有调用方不受影响）。

## 新发现问题
1. C2R5 正则键盘撤销/重做依赖 EditText undo/redo，Compose 无等价 API 未带回 —— 已入队
2. C2R7 拖拽行位偏移/高亮动画未复刻（顺序语义与落库已对齐） —— 已入队
3. C2R4 可编辑合并仅覆盖自动任务导入弹窗，词典/替换导入在 association 域（C5） —— 已入队
