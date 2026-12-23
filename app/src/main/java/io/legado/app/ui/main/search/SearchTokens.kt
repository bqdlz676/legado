package io.legado.app.ui.main.search

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentPalette

/**
 * 落文 · 搜索页 token 表（冻结契约 v1，色值 / 曲线 / 时长不可变）
 *
 * 来源：切片-03「颜色 Token 系统」只允许全站 12 个语义色；切片-13 搜索页；切片-15 动效铁律。
 * 本子域不引 MaterialTheme，不写 Material ripple；颜色只许从这里取，其余类只读不改。
 * 色值与阅读页 [io.legado.app.ui.book.read.ink.InkTokens]、发现页 InkExploreTokens 同口径，
 * 禁止在本目录另立独立色值。
 *
 * 单源收口（D23）：12 色语义 token 的唯一真值源是
 * io.legado.app.ui.components.ComponentPalette，本对象只做 Compose 类型转换
 * （Long → [Color]）。缓动曲线与共享时长同样回指 palette 单源，域内不复制控制点与
 * 毫秒字面量；合同断言见 GlobalMotionTokensTest。
 */
object SearchTokens {

    // ─────────────────────────── 12 色语义 Token（冻结名） ───────────────────────────

    /** --bg-page 宣纸底 #F7F1E6 */
    val BG_PAGE: Color = Color(ComponentPalette.BG_PAGE)

    /** --bg-surface 绢帛面（输入框 / 条目底）#EFE8D8 */
    val BG_SURFACE: Color = Color(ComponentPalette.BG_SURFACE)

    /** --bg-overlay 磨砂遮罩 rgba(26,20,16,.45)，0x73 ≈ .451 */
    val BG_OVERLAY: Color = Color(ComponentPalette.BG_OVERLAY)

    /** --text-primary 正文墨色 #1A1410 */
    val TEXT_PRIMARY: Color = Color(ComponentPalette.TEXT_PRIMARY)

    /** --text-secondary 茶褐（作者 / 题注副文）#5C4F3A */
    val TEXT_SECONDARY: Color = Color(ComponentPalette.TEXT_SECONDARY)

    /** --text-tertiary 云灰（占位 / 引导小字 / 未命中）#9B9687 */
    val TEXT_TERTIARY: Color = Color(ComponentPalette.TEXT_TERTIARY)

    /** --text-accent 朱砂（命中片段高亮）#C23B2E */
    val TEXT_ACCENT: Color = Color(ComponentPalette.TEXT_ACCENT)

    /** --brand-gold 暖金（加载点 / 聚焦辉光 / 推荐标记）#D4A54A */
    val BRAND_GOLD: Color = Color(ComponentPalette.BRAND_GOLD)

    /** --brand-copper 古铜（离线标记）#8B6914 */
    val BRAND_COPPER: Color = Color(ComponentPalette.BRAND_COPPER)

    /** --color-link 链接（同朱砂）#C23B2E */
    val COLOR_LINK: Color = Color(ComponentPalette.COLOR_LINK)

    /** --color-divider 墨色细线 rgba(26,20,16,.08)，0x14 ≈ .078 */
    val COLOR_DIVIDER: Color = Color(ComponentPalette.COLOR_DIVIDER)

    /** --color-glow 暖金辉光 rgba(212,165,74,.3)，0x4D ≈ .302 */
    val COLOR_GLOW: Color = Color(ComponentPalette.COLOR_GLOW)

    // ─────────────────────────── 缓动曲线（切片-15，值不可变） ───────────────────────────

    /** 结果 stagger 浮入 cubic-bezier(.22,.61,.36,1)：减速入，稳落。 */
    val CARD_REVEAL: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.CARD_ENTER_EASING[0],
        ComponentPalette.CARD_ENTER_EASING[1],
        ComponentPalette.CARD_ENTER_EASING[2],
        ComponentPalette.CARD_ENTER_EASING[3],
    )

    /** 聚焦 spring 回弹 cubic-bezier(.34,1.56,.64,1)：overshoot 回弹。 */
    val FOCUS_SPRING: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.BUBBLE_EASING[0],
        ComponentPalette.BUBBLE_EASING[1],
        ComponentPalette.BUBBLE_EASING[2],
        ComponentPalette.BUBBLE_EASING[3],
    )

    /** 状态匀速过渡 cubic-bezier(.4,0,.2,1)。 */
    val PAGE_TURN: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.PAGE_TURN_EASING[0],
        ComponentPalette.PAGE_TURN_EASING[1],
        ComponentPalette.PAGE_TURN_EASING[2],
        ComponentPalette.PAGE_TURN_EASING[3],
    )

    /** 遮罩淡入淡出 cubic-bezier(.4,0,.6,1)。 */
    val SCRIM: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.MASK_EASING[0],
        ComponentPalette.MASK_EASING[1],
        ComponentPalette.MASK_EASING[2],
        ComponentPalette.MASK_EASING[3],
    )

    // ─────────────────────────── 时长（毫秒，切片-15 全局统一） ───────────────────────────

    /** 微交互（点触泛色 / 按下回弹）120ms。 */
    val DURATION_MICRO: Long = ComponentPalette.DURATION_MICRO.toLong()

    /**
     * 卡片 / 气泡 250 档，转发 [ComponentPalette.DURATION_CARD]（规格 duration-card-ms=250）。
     * 结果 stagger 逐条错开另见 [STAGGER_STEP_MS]；reveal 逐条 350 编排另见
     * InkMotion.revealTween / STAGGER_STEP_MS，本值不管逐条浮入编排时长。
     */
    val DURATION_CARD: Long = ComponentPalette.DURATION_CARD.toLong()

    /** 页面 / 状态转场 350ms。 */
    val DURATION_PAGE: Long = ComponentPalette.DURATION_PAGE.toLong()

    /** 遮罩淡入淡出 200ms。 */
    val DURATION_SCRIM: Long = ComponentPalette.DURATION_MASK.toLong()

    // ─────────────────────────── 布局常数（切片-13 / 切片-03 搜索页行） ───────────────────────────

    /** 页面左右边距。 */
    val PAGE_PADDING = 16.dp

    /** 输入框高度。 */
    val INPUT_HEIGHT = 48.dp

    /** 输入框聚焦浮起位移（soft shadow 聚焦时输入框浮起）。 */
    val INPUT_FOCUS_LIFT = 4.dp

    /** 输入框底线宽 1dp（subtle border 云灰 1px 底线）。 */
    val INPUT_BORDER_WIDTH = 1.dp

    /** 条目之间槽距（规格 U8：结果行行间距 sp_4）。 */
    val ROW_GAP = 4.dp

    /**
     * 结果条最小高度 56dp（规格 U8：结果行高 56dp）。
     * 用下限而非定高：无作者 / 摘要时单行书名也保住 ≥48dp 触控热区，两行内容不被挤贴边。
     */
    val RESULT_ROW_MIN_HEIGHT = 56.dp

    /** 结果条书名字号 14sp（规格 U8：结果标题 text14）。 */
    const val RESULT_TITLE_FONT_SIZE_SP: Int = 14

    /**
     * 结果条大字体档最小高度 72dp（规格 R-V-247：2.0x 下结果行高从 56dp 提到 72dp）。
     * 行高按字体缩放因子分档，不是死 56dp；1.0x～1.3x 档仍取 [RESULT_ROW_MIN_HEIGHT]。
     */
    val RESULT_ROW_MIN_HEIGHT_LARGE = 72.dp

    /** 大字体档书名 18sp（规格 R-V-248：字阶全档同步放大、字族不变；14sp 档同步抬一档）。 */
    const val RESULT_TITLE_FONT_SIZE_SP_LARGE: Int = 18

    /** 输入框内容内边距 12dp（规格 R-V-1468：输入框内边距 sp_12）。 */
    val INPUT_CONTENT_PADDING = 12.dp

    /**
     * 输入框宽度占父宽比例上限。
     * 切片-13 规格只写「居中一个输入框」，未给数值；0.9 为视觉裁决：左右各留 5% 余量，
     * 窄于通栏、与页面 16dp 边距口径接近，宽屏 / 平板不被拉成满框。
     * （规格无数值，本比例是设计裁决而非规格明文；改动需同步复核结果列表左右留白。）
     */
    const val INPUT_MAX_WIDTH_RATIO: Float = 0.9f

    /** 顶部提示条高度 40dp（规格 R-V-1477：浮层顶部 40dp 提示条）。 */
    val TIP_BAR_HEIGHT = 40.dp

    /** 提示条右端触控位宽 48dp（规格 R-V-1477：留给功能层，无动作时也留空位）。 */
    val TIP_BAR_ACTION_SLOT = 48.dp

    /** 骨架屏行数（规格 R-V-1476：结果区 6 行骨架）。 */
    const val SKELETON_ROW_COUNT: Int = 6

    /** 骨架行左侧图标位 24dp（规格 R-V-1476）。 */
    val SKELETON_ICON_SIZE = 24.dp

    /** 骨架长条宽度占比 60%（规格 R-V-1476：两条文字条 60%、40% 宽）。 */
    const val SKELETON_BAR_LONG_RATIO: Float = 0.6f

    /** 骨架短条宽度占比 40%（规格 R-V-1476）。 */
    const val SKELETON_BAR_SHORT_RATIO: Float = 0.4f

    /** 骨架灰块底色（同 CardTokens.skeletonShade：云灰 15% 透在纸白上；真值源 ComponentPalette.SKELETON_SHADE）。 */
    val SKELETON_SHADE: Color = Color(ComponentPalette.SKELETON_SHADE)

    /** 提示条底色（同 CardTokens.shadowPressed：朱砂 30% 透底，rgba(194,59,46,.3)；真值源 ComponentPalette.SHADOW_ACCENT_PRESSED）。 */
    val TIP_BAR_BG: Color = Color(ComponentPalette.SHADOW_ACCENT_PRESSED)

    // ─────────────────────────── 圆角档（规格 R-V-106：r_4/r_8/r_12/r_16/r_20） ───────────────────────────

    /** 圆角 r_8：骨架块 / 小标签等中型圆角。 */
    val r_8 = 8.dp

    /** 圆角 r_12：输入框轮廓（规格 R-V-1468：圆角 r_12）。 */
    val r_12 = 12.dp

    /** 历史 / 热门标签内边距横向。 */
    val CHIP_PADDING_H = 12.dp

    /** 标签槽距。 */
    val CHIP_GAP = 10.dp

    /** 历史记录保留条数上限。 */
    const val HISTORY_LIMIT: Int = 12

    /** 热门词条展示上限。 */
    const val HOT_LIMIT: Int = 10

    /** 结果列表单次渲染上限（兜底防爆列表，超出由分页继续取）。 */
    const val RESULT_PAGE_LIMIT: Int = 100

    /** 查询词长度上限：超长词在此截断，避免 LIKE / 高亮切分出现退化输入（兜底边界）。 */
    const val QUERY_MAX_LEN: Int = 50

    /** 加载更多触发去抖窗口（ms）：滚动到底连发只取首次，窗口内重复触发被抑制。 */
    const val LOAD_MORE_DEBOUNCE_MS: Long = 200L

    /** 查询输入即查的去抖窗口（ms）：停手该时长后才发一次自动检索；组词结束按此窗口重新起算。 */
    const val QUERY_DEBOUNCE_MS: Long = 300L

    /** stagger 逐条错开毫秒数（最多错 8 条）。 */
    const val STAGGER_STEP_MS: Int = 45

    /** stagger 最大错开条数。 */
    const val STAGGER_MAX_INDEX: Int = 8

    // ─────────────────────────── 测速 / 分级软窗口常数（X20 接线） ───────────────────────────

    /**
     * 首结果分级软窗口（ms）：2000。
     * 窗口内回源的书源进快档先显；窗口关闭后到达的源继续跑、结果追加进同一列表。
     * 定时器独立于结果到达，只做分级与收口，不取消在途源；单源超时仍归模型层 30s 口径。
     */
    const val SEARCH_SOFT_WINDOW_MS: Long = 2000L

    /** 换源半屏顶部圆角。 */
    val SHEET_TOP_RADIUS = 20.dp

    /** 换源半屏候选源条目最小高度（触控热区下限，与结果条同口径）。 */
    val SHEET_ROW_MIN_HEIGHT = 56.dp

    /** 换源半屏拖拽柄宽度 / 高度。 */
    val SHEET_HANDLE_WIDTH = 36.dp
    val SHEET_HANDLE_HEIGHT = 4.dp

    // ─────────────────────────── 文案（切片-13 逐字） ───────────────────────────

    /** 输入框下方引导小字（云灰 12sp），空态同文兜底。 */
    const val HINT_GUIDE: String = "搜书名、作者、或正文中的任意一句"

    /** 离线兜底文案。 */
    const val OFFLINE_MESSAGE: String = "当前离线，展示本地缓存结果"

    /** 空态主文案（规格 R-V-1474：type_14「无匹配结果」文案位）。 */
    const val EMPTY_TITLE: String = "无匹配结果"

    /** 无结果兜底文案（带查询词占位，空态 type_12 建议位副行）。 */
    const val EMPTY_MESSAGE: String = "没有找到相关内容，换个说法试试"

    /** 检索失败兜底文案。 */
    const val ERROR_MESSAGE: String = "检索暂时不可用"

    /** 重试按钮文案。 */
    const val RETRY_LABEL: String = "重试"

    /** 翻页在途脚注文案（底部加载更多）。 */
    const val LOAD_MORE_HINT: String = "正在加载更多…"

    /** 无更多结果收口脚注文案。 */
    const val LOAD_MORE_END: String = "没有更多了"

    /** 历史分区标题。 */
    const val HISTORY_TITLE: String = "搜索历史"

    /** 热门分区标题（本机高频词档）。 */
    const val HOT_TITLE: String = "热门"

    /** 热门回落档标题：最近搜索历史回流。 */
    const val HOT_TITLE_HISTORY: String = "最近搜过"

    /** 热门回落档标题：随包内置精选典籍词。 */
    const val HOT_TITLE_SEED: String = "猜你想搜"

    /** 清空历史文案。 */
    const val CLEAR_HISTORY_LABEL: String = "清空历史"

    /** 换源半屏标题。 */
    const val SOURCE_SHEET_TITLE: String = "选择来源"

    /** 换源半屏无源兜底文案。 */
    const val SOURCE_SHEET_EMPTY: String = "暂无可用来源"

    /** 换源半屏推荐源标记。 */
    const val SOURCE_SHEET_RECOMMENDED: String = "推荐"

    /** 换源半屏当前源标记（书架已藏书卷正在使用的源）。 */
    const val SOURCE_SHEET_CURRENT: String = "当前"

    /** 换源半屏未响应来源分区标题。 */
    const val SOURCE_SHEET_FAILED_TITLE: String = "未响应来源"

    /** 未响应来源超出展示上限时的剩余计数兜底文案（占位 N 由展示层填入）。 */
    const val SOURCE_SHEET_FAILED_MORE: String = "另有 %d 个源未响应"

    // ─────────────────────────── 性能预算（切片-08 红线，bench 写死断言） ───────────────────────────

    /** 模型层单帧预算（ms，60fps 一帧 16.6ms）；匹配 / 高亮 / 归约必须落在其内。 */
    const val FRAME_BUDGET_MS: Double = 16.0

    /** 纯模型阶段预算（ms）：状态归约、分词高亮这类轻量路径 ≤ 4ms。 */
    const val MODEL_BUDGET_MS: Double = 4.0
}
