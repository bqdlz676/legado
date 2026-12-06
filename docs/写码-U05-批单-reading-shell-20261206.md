# U05 阅读页骨架 · 写码回执（20261206）

范围：`ui2/reading/` 三包 12 件主代码 + 3 件 JUnit 测试；只新增于 `ui2/`，未改旧 `ui/`，未 git 写，未本地编译，未联网。

## 12 件清单与行数
- state（纯 Kotlin，零 Compose，可单测）：ReadingUiState(39) 四态 sealed + EmptyReason 三枚举；ReadingEvent(25) 中央点按/翻页/目录/换肤；ReadingViewport(27) 版心几何，textWidthPx 与 linesPerPage；ReadingFormat(37) 进度/章节标签/空态文案纯函数。
- view（Compose）：ReadingScreen(100) 顶层 when 四分支 + 中央点按切工具栏；ReadingPager(92) 按 linesPerPage 切片分页，右下角页码 textTertiary alpha 0.6；ReadingToolbar(92) 四键浮层 frostedGlass，AnimatedVisibility 上滑收起；ReadingEmptyError(109) 空/错统一图标+文案+按钮。
- skeleton（Compose）：ReadingSkeleton(63) paperSunken 灰条按版心行数排布；SkeletonShimmer(56) 横向扫光 alpha ≤0.12，reduced 静止；ReadingProgressBar(34) 底部 2dp 细线 gold2 / strokeHairline；ReadingPreview(86) 四态各一 + 三皮肤，共 6 个 @Preview。
- 主代码合计 760 行；颜色全部取 `LocalSkin.current.palette`，无硬编码色值，无 material3，文字一律 BasicText。

## 四态各自表现
- Loading：骨架灰条 + 低调扫光，行数取默认版心 linesPerPage；无正文也有骨架兜底。
- Content：BasicText 排版，行高 = 18sp × SkinType.lineHeight；底部进度细线；段落为空列表时出一行兜底占位，不留白。
- Empty：图标 + hint 引导文案；actionLabel 非空才画主按钮，不画幽灵键。
- Error：图标 + reason 原因；retryable=true 才画重试键，否则只给文案。

## 空态文案三条
- NoBook：还没有选书。先回书架挑一本想读的书，再回到这里翻开它。
- NoContent：这一章暂时没有正文。可以换一章看看，或下拉刷新目录重新载入。
- FilteredOut：当前筛选条件下没有可显示的段落。放宽筛选范围后再试。

## 降级策略逐条
- 毛玻璃：`blurEnabled=false` 时 frostedGlass 自身退化为 scrim 叠层，不删叠层、不留空白。
- 动效：reduced 时工具栏时长归 0 瞬时切换；扫光过渡钩子仍注册但取静止位置，不跑循环。
- 数值边界：进度夹 [0,1]；版心宽/高夹 ≥0；行高 ≤0 按 1px；每页行数保底 1；章节总数 ≤0 标签回 "-"；章序越界夹到 1..total。
- 取色：全部走皮肤色板槽位，组件内不写死颜色；无 foundation 以外的 material 依赖。

## 测试条数（org.junit，禁 kotlin.test）
- ReadingFormatTest 16；ReadingViewportTest 12；ReadingUiStateTest 12；合计 40 条。

## 未验证项
- Compose 渲染、@Preview 出图、真机观感与帧率待云端 CI（本地禁编译）；本单未接 Legado 排版引擎断行测量，分页为段落级切片。
- 设置 / 空态动作 / 重试尚无对应 ReadingEvent，壳层暂挂 TapCenter，待后续事件单回灌；真实版心尺寸待布局层约束回灌替换默认值。

RECEIPT: U05 | 新建 12 | 测试 40 条 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-U05-批单-reading-shell-20261206.md
