# U06 书架页骨架（state / view / skeleton 三包）· 写码回执（20261206）

范围：`ui2/shelfpage/` 三包 12 件主代码 + 3 件 JUnit 测试；未改旧 `ui/`，未 git 写，未本地编译，未联网。仓库无 material3，只用 foundation / ui / ui.graphics / runtime / animation-core，文字全 `BasicText`。

## 12 件清单与行数
- state（纯 Kotlin，可单测）：ShelfBook(45) 进度夹 0..1、未读负收敛 0、书脊宽下限 24dp；ShelfUiState(56) 四态 sealed + Empty 文案兜底校验；ShelfEvent(24) Open/LongPress/Import/Retry/SwitchSkin；ShelfGrouping(79) 四组分组 + 三口径稳定排序。
- view（Compose）：ShelfScreen(68) 顶栏 + 四态分派，Content 走 LazyRow；ShelfSpine(62) 竖排逐字书名 + spineShadow/spineGild；ShelfTopBar(127) 毛玻璃底衬 + Canvas 线稿导入/排序按钮；ShelfStates(113) Loading/Empty/Error 统一渲染。
- skeleton（Compose）：ShelfSkeleton(62) 高低不等书脊占位条，reduced 静止；ShelfOfflineNotice(65) 断网横幅；ShelfEmptyIllustration(107) Canvas 空架线稿三态变体；ShelfPreview(79) 6 套预览。
- 主代码合计 887 行；测试 324 行。

## 四态表现
- Loading：骨架条低幅呼吸（reduced 静止，时长取 medium 档），带 progress 与 step 文案。
- Content：LazyRow 横向滚动书脊；单击 Open，长按 LongPress；selectedId 由状态层持有。
- Empty：线稿 + 引导文案 + 动作按钮；`isWellFormed` 要求 hint 与 actionLabel 至少一项非空。
- Error：可重试态给理由 + 重试按钮；离线态走专门横幅。

## 空态三文案（契约默认值，接线层可覆盖）
- NoBooks：hint「架上还空着，先导入一批书吧。」动作「去导入」→ Import。
- NothingMatched：hint「没有匹配到书，换个关键词或筛选试试。」动作「清除筛选」→ Import 位预留。
- ImportNever：hint「书架还空着，先从书源导入一批书吧。」动作「去导入」→ Import。

## 断网处理
- Error.offline=true 时渲染 ShelfOfflineNotice：标题「当前断网」(warn 色)，说明「书架仅展示已缓存书籍，联网后会自动同步更新；已缓存的书仍可正常阅读」，按钮「重试连接」→ Retry。
- 普通错误与断网文案分流，不共用一套；非 retryable 错误只展示理由，不留假按钮。

## 测试条数（org.junit，禁 kotlin.test）
- ShelfGroupingTest 14（四组归类、空组剔除、空列表不崩、三排序稳定、同进度/同标题稳定、NaN 归未读）。
- ShelfUiStateTest 13（四态构造、Empty 兜底、hasAction、离线标记、选中态、枚举三值）。
- ShelfBookTest 13（0/1 边界、越界与 NaN/无穷收敛、未读负收敛、宽度下限、身份字段回环）。
- 合计 40 条，只写未跑。

## 未验证项
- Compose 渲染、@Preview 出图、真机观感与帧率待云端 CI 与真机（本地禁编译）；排序事件口径、书脊选中高亮、封面噪声图由后续单接线。
- 边界未配专测：空标题竖排、超长书名、spineWidth NaN；归一已兜底，验收轮可补。
- 视觉规格（书脊高度、骨架条宽、线稿比例）为兜底取值，落文切片后以切片为准回填。

RECEIPT: U06 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U06-批单-shelf-shell-20261206.md
