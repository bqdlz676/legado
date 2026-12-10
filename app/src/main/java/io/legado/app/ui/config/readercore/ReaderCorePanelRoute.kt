package io.legado.app.ui.config.readercore

/**
 * 阅读核心面板路由清单（设置页「阅读」分组注册项 ↔ 面板宿主的稳定标识）。
 *
 * 每个枚举值对应一个经 core Host 收口的阅读域能力；面板本体在 [ReaderCorePanelHost]，
 * 注册行由 `b3ReaderCorePanelRows` 装配进 B3 设置页「阅读」分组。
 *
 * 口径：本枚举只持有稳定 id / 标题 / 摘要 / 搜索别名，不持副作用；点击动作由注册行
 * 的 onClick 回调经 `openPanel(route)` 上交设置页宿主挂面板。
 */
enum class ReaderCorePanelRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：当前 core 口径一句话说明。 */
    val summary: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {
    /** 在读进度 + 阅读计时：core 章页位置 / 周入账统计面板。 */
    PROGRESS_AND_TIMER(
        id = "reader-core-progress-timer",
        title = "阅读进度与计时",
        summary = "章页位置、在读进度与累计阅读时长统计",
        keywords = listOf("progress", "timer", "进度", "计时", "时长", "reading"),
    ),

    /** 周账视图：自然周切片时长与 <30s 丢弃 / 4h 封顶命中计数，并排 app 区间累加口径。 */
    TIMER_WEEK_LEDGER(
        id = "reader-core-timer-week-ledger",
        title = "周账视图",
        summary = "自然周阅读时长切片；<30s 丢弃 / 4h 封顶命中计数，对照 app 区间累加口径",
        keywords = listOf("timer", "week", "ledger", "周账", "时长", "丢弃", "封顶", "reading"),
    ),

    /** 阅读进度台账：core 0 基章页位置与 app 1 基 / 末章 1f 换算对照，缺卷以 -1 占位。 */
    PROGRESS_LEDGER(
        id = "reader-core-progress-ledger",
        title = "阅读进度台账",
        summary = "0 基章页位置 ↔ app 1 基 / 末章读完 1f 换算对照；缺卷以 -1 占位",
        keywords = listOf("progress", "ledger", "台账", "进度", "章页", "换算", "占位"),
    ),

    /** 环比报表：上期 vs 本期 + Up / Down / Flat / None 趋势判定。 */
    STAT_REPORT(
        id = "reader-core-stat-report",
        title = "环比报表",
        summary = "上期 vs 本期环比；上升 / 下降 / 持平 / 不可比趋势判定",
        keywords = listOf("report", "trend", "环比", "报表", "上升", "下降", "持平", "不可比"),
    ),

    /** 页眉 / 页脚模板装配：槽位取舍与截断位统计面板。 */
    TEMPLATE_HEADER_FOOTER(
        id = "reader-core-template-header-footer",
        title = "页眉页脚模板",
        summary = "书名 / 章节 / 页码 / 进度槽位取舍与截断位",
        keywords = listOf("header", "footer", "页眉", "页脚", "模板", "tip"),
    ),

    /** 翻页守卫：翻页可行性与进度换算面板。 */
    PAGE_TURN(
        id = "reader-core-page-turn",
        title = "翻页守卫",
        summary = "翻页可行性拦截、全书 / 章内进度与剩余页",
        keywords = listOf("turn", "page", "翻页", "守卫", "进度"),
    ),

    /** 选词菜单：选中文段与动作项可用集面板。 */
    SELECTION_MENU(
        id = "reader-core-selection-menu",
        title = "选词菜单",
        summary = "选中文段、动作项可用集与端点交换 / 翻转记录",
        keywords = listOf("selection", "menu", "选词", "菜单", "高亮", "批注"),
    ),

    /** 文本变换：繁简 / 全半角 / 大小写变换面板。 */
    TEXT_TRANSFORM(
        id = "reader-core-text-transform",
        title = "文本变换",
        summary = "繁简 / 全半角 / 大小写变换与未命中保留记录",
        keywords = listOf("transform", "convert", "繁简", "变换", "转换", "简繁"),
    ),

    /** 字号分级 + 行距分行：字号档位、行高 / 段间距 / 每页行数面板。 */
    TYPOGRAPHY(
        id = "reader-core-typography",
        title = "字号与行距",
        summary = "字号分级、首行缩进、行高、段间距与每页行数",
        keywords = listOf("typography", "font", "lineheight", "字号", "行距", "分级"),
    ),

    /** 阅读位置：章内页步进、跳页与章末章首挡回位置快照。 */
    READ_POSITION(
        id = "reader-core-read-position",
        title = "阅读位置",
        summary = "章内页步进、跳页与章末章首挡回位置快照",
        keywords = listOf("position", "page", "chapter", "位置", "步进", "翻页", "章内页"),
    ),

    /** 位置恢复与撤销：保存 / 取回 / 撤销栈与跨书清栈记录。 */
    READ_RESTORE(
        id = "reader-core-read-restore",
        title = "位置恢复与撤销",
        summary = "保存 / 取回 / 撤销栈与跨书清栈记录",
        keywords = listOf("restore", "undo", "save", "恢复", "撤销", "位置", "栈"),
    ),

    /** 读印位：章数与批注章数排印位、印距钳制。 */
    READ_SEAL(
        id = "reader-core-read-seal",
        title = "读印位",
        summary = "章数与批注章数排印位、印距钳制",
        keywords = listOf("seal", "dot", "badge", "印位", "读印", "批注", "印距"),
    ),

    /** 阅读目标：日分钟 / 月本数目标、连续达标与当日达成。 */
    READING_GOAL(
        id = "reader-core-reading-goal",
        title = "阅读目标",
        summary = "日分钟 / 月本数目标、连续达标与当日达成",
        keywords = listOf("goal", "target", "streak", "目标", "分钟", "本数", "达标"),
    ),

    /** 阅读速度：滑动窗口字数 / 分钟速率与样本剔除记录。 */
    READING_SPEED(
        id = "reader-core-reading-speed",
        title = "阅读速度",
        summary = "滑动窗口字数 / 分钟速率与样本剔除记录",
        keywords = listOf("speed", "cpm", "window", "速度", "速率", "字数", "窗口"),
    ),

    /** 阅读会话：开口段时长、翻页次数与暂停 / 恢复记账。 */
    READING_SESSION(
        id = "reader-core-reading-session",
        title = "阅读会话",
        summary = "开口段时长、翻页次数与暂停 / 恢复记账",
        keywords = listOf("session", "segment", "pause", "会话", "时长", "翻页", "暂停"),
    ),

    /** 阅读滚动条：测量、拖动、滑块高度与滚动进度。 */
    READER_SCROLLBAR(
        id = "reader-core-reader-scrollbar",
        title = "阅读滚动条",
        summary = "测量、拖动、滑块高度与滚动进度",
        keywords = listOf("scrollbar", "thumb", "offset", "滚动条", "滑块", "拖动", "进度"),
    ),

    /** 顶底栏显隐：切换 / 定时隐藏 / 压制期拒收状态。 */
    READER_CHROME(
        id = "reader-core-reader-chrome",
        title = "顶底栏显隐",
        summary = "切换 / 定时隐藏 / 压制期拒收状态",
        keywords = listOf("chrome", "toolbar", "hide", "顶栏", "底栏", "显隐", "定时隐藏"),
    ),

    /** 字体回退：回退链下探、缺字 tofu 与循环引用去重。 */
    FONT_FALLBACK(
        id = "reader-core-font-fallback",
        title = "字体回退",
        summary = "回退链下探、缺字 tofu 与循环引用去重",
        keywords = listOf("font", "fallback", "tofu", "字体", "回退", "缺字", "链"),
    ),

    /** 章节徽标：状态档位归一、批注优先与汇总档位。 */
    CHAPTER_BADGE(
        id = "reader-core-chapter-badge",
        title = "章节徽标",
        summary = "状态档位归一、批注优先与汇总档位",
        keywords = listOf("badge", "annotation", "status", "徽标", "批注", "档位", "目录"),
    ),

    /** 章节预取：前后窗口、在飞计数与失败跳过。 */
    CHAPTER_PREFETCH(
        id = "reader-core-chapter-prefetch",
        title = "章节预取",
        summary = "前后窗口、在飞计数与失败跳过",
        keywords = listOf("prefetch", "queue", "inflight", "预取", "章节", "窗口", "在飞"),
    ),

    /** 章节预览：条目选中、前后移与去重填充。 */
    CHAPTER_PREVIEW(
        id = "reader-core-chapter-preview",
        title = "章节预览",
        summary = "条目选中、前后移与去重填充",
        keywords = listOf("preview", "snippet", "entry", "预览", "摘要", "条目", "选中"),
    ),

    /** 字体列表：筛选、单选独占与缺失标记。 */
    FONT_LIST_PANE(
        id = "reader-core-font-list-pane",
        title = "字体列表",
        summary = "筛选、单选独占与缺失标记",
        keywords = listOf("font", "filter", "missing", "字体", "列表", "筛选", "缺失"),
    ),

    /** 字号刻度板：预设档位、微调、行距与提交。 */
    FONT_SIZE_PLATE(
        id = "reader-core-font-size-plate",
        title = "字号刻度板",
        summary = "预设档位、微调、行距与提交",
        keywords = listOf("font", "size", "spacing", "preset", "字号", "行距", "刻度"),
    ),

    /** 行网格：基线行、内容高度与首行缩进。 */
    LINE_GRID(
        id = "reader-core-line-grid",
        title = "行网格",
        summary = "基线行、内容高度与首行缩进",
        keywords = listOf("line", "grid", "baseline", "行", "网格", "基线", "排版"),
    ),

    /** 字距压缩：字形宽度、压缩条目与节省宽度。 */
    LINE_KERN(
        id = "reader-core-line-kern",
        title = "字距压缩",
        summary = "字形宽度、压缩条目与节省宽度",
        keywords = listOf("kern", "glyph", "squeeze", "字距", "压缩", "字形"),
    ),

    /** 迷你页导览：游标位置与章节刻度映射。 */
    PAGE_MINI(
        id = "reader-core-page-mini",
        title = "迷你页导览",
        summary = "游标位置与章节刻度映射",
        keywords = listOf("mini", "thumb", "mark", "迷你", "导览", "刻度"),
    ),

    /** 页面滑杆：区间、步进对齐与拖拽态。 */
    PAGE_SLIDER(
        id = "reader-core-page-slider",
        title = "页面滑杆",
        summary = "区间、步进对齐与拖拽态",
        keywords = listOf("slider", "seek", "step", "滑杆", "区间", "步进"),
    ),

    /** 页缩略图：总页、当前页与标记清单。 */
    PAGE_THUMB(
        id = "reader-core-page-thumb",
        title = "页缩略图",
        summary = "总页、当前页与标记清单",
        keywords = listOf("thumb", "mark", "page", "缩略", "标记", "页码"),
    ),

    /** 页面主题：主题令牌、过渡时长与上一主题。 */
    PAGE_THEME(
        id = "reader-core-page-theme",
        title = "页面主题",
        summary = "主题令牌、过渡时长与上一主题",
        keywords = listOf("theme", "token", "transition", "主题", "令牌", "切换"),
    ),

    /** 翻页动效：拖拽比例、动效类型与帧节拍。 */
    PAGE_TURN_EFFECT(
        id = "reader-core-page-turn-effect",
        title = "翻页动效",
        summary = "拖拽比例、动效类型与帧节拍",
        keywords = listOf("turn", "curl", "drag", "翻页", "动效", "拖拽"),
    ),

    /** 滚动惯性：偏移、速度与边界吸附。 */
    SCROLL_BEAT(
        id = "reader-core-scroll-beat",
        title = "滚动惯性",
        summary = "偏移、速度与边界吸附",
        keywords = listOf("beat", "inertia", "fling", "滚动", "惯性", "甩动"),
    ),

    /** 章节分隔线：样式层级、层级选中与同层去重记录。 */
    CHAPTER_RULE(
        id = "reader-core-chapter-rule",
        title = "章节分隔线",
        summary = "样式层级、层级选中与高层级强制虚线 / 同层去重记录",
        keywords = listOf("chapter", "rule", "divider", "分隔线", "层级", "虚线"),
    ),

    /** 字号预览：字号行距装配、每行字数与容量截断记录。 */
    FONT_PREVIEW(
        id = "reader-core-font-preview",
        title = "字号预览",
        summary = "字号行距装配、每行字数、一屏行数与容量截断记录",
        keywords = listOf("font", "preview", "sample", "字号", "预览", "每行字数", "截断"),
    ),

    /** 字号行距规则：字号倍数设定、推荐行距与兜底回退记录。 */
    FONT_RULE(
        id = "reader-core-font-rule",
        title = "字号行距规则",
        summary = "字号 / 行距倍数设定、按字号推荐行距与越界兜底回退记录",
        keywords = listOf("font", "rule", "leading", "行距", "规则", "推荐"),
    ),

    /** 避头尾悬挂：首尾禁则悬挂、挤压与首尾冲突记录。 */
    LINE_HANGING(
        id = "reader-core-line-hanging",
        title = "避头尾悬挂",
        summary = "首尾禁则悬挂 / 挤压、首尾冲突与无效切点记录",
        keywords = listOf("hanging", "kinsoku", "避头尾", "悬挂", "挤压", "冲突"),
    ),

    /** 批注线定位：纵向位置、页眉页脚避让与相邻碰撞记录。 */
    LINE_MARK(
        id = "reader-core-line-mark",
        title = "批注线定位",
        summary = "批注线纵向位置、页眉页脚避让与相邻锚点碰撞记录",
        keywords = listOf("mark", "offset", "avoid", "批注", "定位", "避让", "碰撞"),
    ),

    /** 行标尺：基线排布、每屏行数与底部余量记录。 */
    PAGE_RULER(
        id = "reader-core-page-ruler",
        title = "行标尺",
        summary = "基线排布、每屏行数、底部余量与测量失败保留记录",
        keywords = listOf("ruler", "baseline", "lines", "标尺", "基线", "余量"),
    ),

    /** 页堆：栈内页、新开 / 弹出与超上限挤出记录。 */
    PAGE_STACK(
        id = "reader-core-page-stack",
        title = "页堆",
        summary = "栈内页与纵深、新开 / 弹出、同槽覆盖与超上限挤出记录",
        keywords = listOf("stack", "page", "push", "pop", "页堆", "栈", "挤出"),
    ),

    /** 显示元素显隐：模式解析、覆盖持久化与隐藏计数记录。 */
    PAGE_SHOW(
        id = "reader-core-page-show",
        title = "显示元素显隐",
        summary = "模式解析、元素手动覆盖、基线可见性与隐藏计数记录",
        keywords = listOf("show", "visible", "header", "footer", "显隐", "覆盖", "可见性"),
    ),

    /** 卷轴余量：余量缺口、建议外露与安全余量记录。 */
    SCROLL_ROD(
        id = "reader-core-scroll-rod",
        title = "卷轴余量",
        summary = "滚轴余量缺口、建议外露与安全余量 / 数据缺失记录",
        keywords = listOf("rod", "remainder", "exposed", "卷轴", "余量", "外露"),
    ),

    /** 摆动惯性：余速、回弹帧数与过冲判定记录。 */
    SCROLL_SWAY(
        id = "reader-core-scroll-sway",
        title = "摆动惯性",
        summary = "初速度 / 阻尼衰减、余速、回弹帧数与过冲判定记录",
        keywords = listOf("sway", "damping", "rebound", "摆动", "惯性", "回弹", "过冲"),
    ),

    /** 卷轴展开：剩余长度、剩余圈数与展开百分比记录。 */
    SCROLL_UNROLL(
        id = "reader-core-scroll-unroll",
        title = "卷轴展开",
        summary = "剩余长度、剩余圈数、展开百分比与完全展开记录",
        keywords = listOf("unroll", "turns", "progress", "卷轴", "展开", "剩余圈数"),
    ),

    /** 阅读冲刺计时：轮次、阶段、计时增量与休息跳过记录。 */
    READING_SPRINT(
        id = "reader-core-reading-sprint",
        title = "阅读冲刺计时",
        summary = "冲刺轮次 / 阶段 / 计时增量、跳过休息与空闲 / 完成态忽略记录",
        keywords = listOf("sprint", "focus", "break", "冲刺", "计时", "专注", "休息"),
    ),

    /** 阅读主题：主题种类、自动夜间、光感与调色板覆盖记录。 */
    READING_THEME(
        id = "reader-core-reading-theme",
        title = "阅读主题",
        summary = "主题种类、自动夜间滞回、光感读数与调色板覆盖 / 低对比记录",
        keywords = listOf("theme", "night", "palette", "主题", "夜间", "调色板", "对比度"),
    ),

    /** 手写墨迹读取：笔画保留、折点简化与均匀重采样记录。 */
    INK_READ(
        id = "reader-core-ink-read",
        title = "手写墨迹读取",
        summary = "笔画保留下标、平方阈值简化与均匀重采样记录",
        keywords = listOf("ink", "stroke", "resample", "墨迹", "笔画", "简化", "重采样"),
    ),

    /** 字号空态：超界 / 屏窄 / 损坏原因与回退档位记录。 */
    FONT_BLANK(
        id = "reader-core-font-blank",
        title = "字号空态",
        summary = "字号超界 / 屏宽过窄 / 设置损坏原因与回退档位记录",
        keywords = listOf("blank", "fallback", "corrupt", "空态", "字号", "回退", "损坏"),
    ),

    /** 版心压线位：内框宽高、边距与缩版心判定记录。 */
    FRAME_LINE(
        id = "reader-core-frame-line",
        title = "版心压线位",
        summary = "内框宽高、首尾边距与版心不足缩版心判定记录",
        keywords = listOf("frame", "inset", "inner", "版心", "压线", "边距", "缩版心"),
    ),

    /** 书口描线：可容纳线数、首尾余量与居中偏移记录。 */
    GILT_LINE(
        id = "reader-core-gilt-line",
        title = "书口描线",
        summary = "可容纳线数、首尾余量、居中偏移与降级 / 空态 / 失败记录",
        keywords = listOf("gilt", "spacing", "margin", "描线", "线数", "余量", "居中"),
    ),

    /** 注音行排：分行容量、纵向留白与基线偏移记录。 */
    RUBY_LINE(
        id = "reader-core-ruby-line",
        title = "注音行排",
        summary = "注音分行容量、上下留白与基线偏移、溢出 / 紧凑记录",
        keywords = listOf("ruby", "furigana", "baseline", "注音", "分行", "留白", "基线"),
    );

    companion object {
        /** 按 id 反查路由；未知 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String): ReaderCorePanelRoute? = entries.firstOrNull { it.id == id }
    }
}
