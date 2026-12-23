package io.legado.app.ui.components

import io.legado.app.ui.book.read.ink.NightPaper

/**
 * 落文组件库 · 纯数值调色板（平台无关层）
 *
 * 这里只持有 12 色语义 token 的原始 ARGB 值、覆盖透明度、时长、缓动参数、
 * 弹簧规格、Sheet 分段比例与尺寸常数。本文件**不引用任何 Compose / Android 类型**，
 * 因此可以在普通 JVM 单测里直接断言；Compose 侧的 [ComponentTokens] 只做类型转换，
 * 全站组件不允许在别处另造色值、曲线或时长。
 *
 * 规格来源：切片-03 颜色 Token 系统（12 变量）、动效层缓动曲线表与 duration 常数；
 * 切片-04 四个专属组件与七态覆盖（默认/悬浮/点击/禁用/加载/空数据/离线）。
 */
object ComponentPalette {

    // ─────────────────────────── 12 色语义 Token（ARGB, 0xAARRGGBB） ───────────────────────────

    /** --bg-page 阅读页纸白 #F7F1E6 */
    const val BG_PAGE: Long = 0xFFF7F1E6

    /** --bg-surface 卡片 / Sheet 绢帛微黄 #EFE8D8 */
    const val BG_SURFACE: Long = 0xFFEFE8D8

    /** --bg-overlay 茶玻遮罩 rgba(26,20,16,.45) */
    const val BG_OVERLAY: Long = 0x731A1410

    /** --text-primary 正文墨色 #1A1410 */
    const val TEXT_PRIMARY: Long = 0xFF1A1410

    /** --text-secondary 副文茶褐 #5C4F3A */
    const val TEXT_SECONDARY: Long = 0xFF5C4F3A

    /** --text-tertiary 辅助 / 占位灰褐 #9B9687 */
    const val TEXT_TERTIARY: Long = 0xFF9B9687

    /** --text-accent 朱砂强调 #C23B2E */
    const val TEXT_ACCENT: Long = 0xFFC23B2E

    /** --brand-gold 暖金 #D4A54A */
    const val BRAND_GOLD: Long = 0xFFD4A54A

    /** --brand-copper 古铜 #8B6914 */
    const val BRAND_COPPER: Long = 0xFF8B6914

    /** --color-link 链接（同朱砂） #C23B2E */
    const val COLOR_LINK: Long = 0xFFC23B2E

    /** --color-divider 细分隔线 rgba(26,20,16,.08) */
    const val COLOR_DIVIDER: Long = 0x141A1410

    /** 墨笔宽度预览条淡墨底 rgba(26,20,16,.20)：旧壳 0x331A1410 等值收口，不随皮肤切换。 */
    const val INK_PREVIEW_TRACK: Long = 0x331A1410L

    /** --color-glow 暖金辉光 rgba(212,165,74,.3) */
    const val COLOR_GLOW: Long = 0x4DD4A54A

    /**
     * 石青（辅助功能色，非 12 色主 token）。Toast 提示态（成功暖金 / 失败朱砂 / 提示石青）、
     * 书架卡作者行等多场景共用；书签、缓存、导入、地图水色与敌对阵营等域亦取本 token。
     * 取传统矿物青的低饱和墨调，不与朱砂、暖金抢视觉。
     */
    const val STONE_BLUE: Long = 0xFF3A6B66

    /**
     * 夜读派生夜纸：与阅读页夜档同走 [NightPaper.derive]（日纸纸底 / 墨 / 暖金主 token 入参），
     * 只算一次供下面两个暗档 token 转发；改日纸真源时两侧跟随复算，不在本件手挑暗 hex。
     */
    private val nightPalette = NightPaper.derive(BG_PAGE, TEXT_PRIMARY, BRAND_GOLD)

    /**
     * 夜读参考页底：转发 derive 夜纸（同色相同压明度）。
     * 12 色主 token 之外的辅助增补：仅用于高亮带 DARK 档向夜纸混色与亮度对账，不进 [mainTokens]；
     * 旧手挑值 #12100E 已废止，避免与 derive 夜纸成两套夜色。
     */
    val BG_PAGE_DARK: Long = nightPalette.paper

    /**
     * 夜读参考正文浅墨：转发 derive 夜墨。
     * 12 色主 token 之外的辅助增补；与 [BG_PAGE_DARK] 成对，不进 [mainTokens]。
     */
    val TEXT_PRIMARY_DARK: Long = nightPalette.ink

    /**
     * 启动动画纯黑底 #0A0C14（切片-01:16 写死）。
     * 12 色语义 token 之外的规格例外增补：不进 [mainTokens] / [auxTokens] / [contrastVariants]，
     * 仅供启动页黑底取用；其余 UI 仍只走语义 token，不在组件内另写裸色值。
     */
    const val SPLASH_BLACK: Long = 0xFF0A0C14L

    // ─────────────────────────── R60 对比度审计变体（主 token 冻结，仅加深 / 提亮派生档，不改原值） ───────────────────────────

    /**
     * 可读三级字色（R60 对比度变体）。
     *
     * 主 [TEXT_TERTIARY] #9B9687 在纸底 / 绢帛面对比度仅 2.63 / 2.42，不达次级辅助档 3.0；
     * 本变体沿云灰褐相同色相压深到 #6E6555，纸底 5.11、绢帛面 4.71，供浅底上真实三级文字
     * （占位 / 辅助说明）取用。主三级色冻结保留，仍用于禁用态 / 遮罩态等 WCAG 豁免档位，
     * 不就地改值。取值与书架域既有可读三级档 `ShelfTokens.TEXT_TERTIARY_READABLE` 逐字一致。
     */
    const val TEXT_TERTIARY_READABLE: Long = 0xFF6E6555L

    /**
     * 加深金变体（R60 对比度变体）。
     *
     * 主 [BRAND_GOLD] #D4A54A 在浅纸 / 绢帛面上作金色前景或金饰图形时对比度 2.01，不达
     * 非文本 AA 3.0；本变体沿暖金相同色相压深到 #7A5E1E，纸底 5.42、绢帛面 4.99。主品牌金
     * 冻结保留（按钮底 / 辉光 / 粒子等品牌场景不动）；本变体只用于浅底上的金色文字与金饰。
     * 与阅读预设 `ReaderColorPresetToken.goldDeep` 逐值一致，避免第二套深金。
     */
    const val BRAND_GOLD_DEEP: Long = 0xFF7A5E1EL

    // ─────────────────────────── 派生档位增补色（12 色主 token 之外，交互档位半透明覆盖） ───────────────────────────

    /** 暖金悬浮阴影 rgba(212,165,74,.45)：卡片 Hover 态投影加深档；常态默认档见 [COLOR_GLOW]。 */
    const val SHADOW_GOLD_HOVER: Long = 0x73D4A54A

    /** 朱砂按下阴影 rgba(194,59,46,.30)：卡片 Pressed 态投影，朱砂反馈按下而非悬停。 */
    const val SHADOW_ACCENT_PRESSED: Long = 0x4DC23B2E

    /** 骨架灰 rgba(155,150,135,.15)：云灰 15% 透纸白，Loading 占位块底色，不铺实灰破坏纸感。 */
    const val SKELETON_SHADE: Long = 0x269B9687

    // ─────────────────────────── 阴影 / 辉光层级（0 平面 / 1 卡片 / 2 浮起 / 3 弹窗） ───────────────────────────
    // 口径：本项目东方纸感以描边 / 辉光为主，刻意不开 Material 默认 elevation；以下层级档只登记
    // 投影 dp、模糊半径与暗底辉光兜底色，供磨砂 / 辉光材质件取档，不强制挂 Modifier.shadow。

    /** 层级 0 平面：无投影（纸底直铺）。 */
    const val ELEVATION_LEVEL_0_DP: Int = 0

    /** 层级 1 卡片：常规绢帛卡投影 1dp。 */
    const val ELEVATION_LEVEL_1_DP: Int = 1

    /** 层级 2 浮起：长按抬起 / 悬浮浮层投影 3dp。 */
    const val ELEVATION_LEVEL_2_DP: Int = 3

    /** 层级 3 弹窗：半屏 / 对话框顶层投影 6dp。 */
    const val ELEVATION_LEVEL_3_DP: Int = 6

    /** 卡片级投影模糊半径（dp）：对齐层级 1。 */
    const val SHADOW_RADIUS_CARD_DP: Int = 6

    /** 浮起级投影模糊半径（dp）：对齐层级 2。 */
    const val SHADOW_RADIUS_RAISED_DP: Int = 12

    /** 弹窗级投影模糊半径（dp）：对齐层级 3。 */
    const val SHADOW_RADIUS_OVERLAY_DP: Int = 20

    /** 暗底辉光兜底：深色背景下投影不可见时，用暖金弱辉光替代层级 2/3 的浮起感。 */
    const val GLOW_DARK_FALLBACK: Long = COLOR_GLOW

    /** 12 色主 token 清单（供自检遍历，顺序即规格顺序） */
    val mainTokens: List<Long> = listOf(
        BG_PAGE, BG_SURFACE, BG_OVERLAY,
        TEXT_PRIMARY, TEXT_SECONDARY, TEXT_TERTIARY, TEXT_ACCENT,
        BRAND_GOLD, BRAND_COPPER, COLOR_LINK, COLOR_DIVIDER, COLOR_GLOW,
    )

    /** 派生档位增补色清单（供自检遍历；与主 token 逐值对账，不得与主 token 撞值） */
    val auxTokens: List<Long> = listOf(
        SHADOW_GOLD_HOVER, SHADOW_ACCENT_PRESSED, SKELETON_SHADE,
    )

    /** R60 对比度变体清单（与 12 档主 token 独立，供自检遍历；不并入 [mainTokens]） */
    val contrastVariants: List<Long> = listOf(
        TEXT_TERTIARY_READABLE, BRAND_GOLD_DEEP,
    )

    // ─────────────────────────── 墨触覆盖透明度 ───────────────────────────

    /** 悬浮：朱砂背景 8%（touchstart 泛朱砂 0→8%） */
    const val PRESS_HOVER_ACCENT_ALPHA: Float = 0.08f

    /** 点击：朱砂背景 16% */
    const val PRESS_DOWN_ACCENT_ALPHA: Float = 0.16f

    /** 禁用：云灰 30% opacity */
    const val DISABLED_OPACITY: Float = 0.30f

    // ─────────────────────────── 时长常数（毫秒，全局统一） ───────────────────────────

    /** 微交互 120ms（墨触回落、列表项朱砂反馈） */
    const val DURATION_MICRO: Int = 120

    /** 卡片 / 气泡 250ms */
    const val DURATION_CARD: Int = 250

    /** 气泡弹入 250ms（spring overshoot） */
    const val DURATION_BUBBLE: Int = 250

    /** 页面转场 350ms */
    const val DURATION_PAGE: Int = 350

    /** 遮罩淡入淡出 200ms */
    const val DURATION_MASK: Int = 200

    /** 成图交叉淡入 200ms（列表缩略图 / 阅读首图；减少动效档下不挂过渡、直出） */
    const val DURATION_IMAGE_FADE: Int = 200

    /** Sheet 弹起 250ms（切片-15「Sheet 弹起 250ms 默认 ease-out」） */
    const val DURATION_SHEET: Int = 250

    /** 翻页掀角 400ms（切片-15「翻页掀角 400ms」）；全站翻页过渡只取此档，不再散落在各皮肤时长档。 */
    const val DURATION_TURN: Int = 400

    /** 启动页粒子编排 2800ms（整段不拆分） */
    const val DURATION_BOOT: Int = 2800

    // ─────────────────────────── 缓动曲线参数（cubic-bezier） ───────────────────────────

    /** 卡片浮入 cubic-bezier(0.22, 0.61, 0.36, 1) 减速入，稳落 */
    val CARD_ENTER_EASING: FloatArray = floatArrayOf(0.22f, 0.61f, 0.36f, 1f)

    /** 气泡弹入 cubic-bezier(0.34, 1.56, 0.64, 1) overshoot 回弹 */
    val BUBBLE_EASING: FloatArray = floatArrayOf(0.34f, 1.56f, 0.64f, 1f)

    /** 翻页掀角 cubic-bezier(0.4, 0, 0.2, 1) 匀速掀、急落 */
    val PAGE_TURN_EASING: FloatArray = floatArrayOf(0.4f, 0f, 0.2f, 1f)

    /** 遮罩淡入淡出 cubic-bezier(0.4, 0, 0.6, 1) 对称，不抢 */
    val MASK_EASING: FloatArray = floatArrayOf(0.4f, 0f, 0.6f, 1f)

    /** Sheet 弹起默认 ease-out：cubic-bezier(0, 0, 0.58, 1)，与 Compose `EaseOut` 同值，起手快、落尾减速。 */
    val SHEET_EASING: FloatArray = floatArrayOf(0f, 0f, 0.58f, 1f)

    // ─────────────────────────── 列表滚动 / 加载指示（切片-15） ───────────────────────────

    /** 列表滚动是否允许橡皮筋回弹；切片-15 定「无橡皮筋回弹」，固定 false，组件不得另开拉伸。 */
    const val LIST_RUBBER_BAND_ENABLED: Boolean = false

    /** 加载指示器点数：固定三个竖排云灰小点（切片-15「三个竖排云灰小点」），不放菊花。 */
    const val LOADER_DOT_COUNT: Int = 3

    /** 加载指示器三点依次亮灭一整圈循环时长（ms）：600ms（切片-15「600ms 循环」）。 */
    const val LOADER_DOT_CYCLE_MS: Int = 600

    // ─────────────────────────── 弹簧规格（spring） ───────────────────────────

    /** 气泡注入回弹弹簧（scale 0.3 → 1.05 → 1.0） */
    const val BUBBLE_SPRING_DAMPING: Float = 0.55f
    const val BUBBLE_SPRING_STIFFNESS: Float = 300f

    /** BottomSheet 升起 / 回弹弹簧 */
    const val SHEET_SPRING_DAMPING: Float = 0.72f
    const val SHEET_SPRING_STIFFNESS: Float = 320f

    /** 卡片入场 / 错峰浮入弹簧 */
    const val REVEAL_SPRING_DAMPING: Float = 0.80f
    const val REVEAL_SPRING_STIFFNESS: Float = 360f

    // ─────────────────────────── BottomSheet 三段高度（占屏高比例） ───────────────────────────

    /** 低段 30% */
    const val SHEET_DETENT_LOW: Float = 0.30f

    /** 中段 60%（人物详情 / 气泡详情默认） */
    const val SHEET_DETENT_MID: Float = 0.60f

    /** 高段 90% */
    const val SHEET_DETENT_HIGH: Float = 0.90f

    /** 拖拽超过该比例且速度向下时关闭，否则回弹到最近分段 */
    const val SHEET_DISMISS_THRESHOLD: Float = 0.12f

    /**
     * 低段超调量：`fraction < SHEET_DETENT_LOW - SHEET_LOW_OVERSHOOT` 视为关闭；
     * 与 core `Contract.DISMISS_THRESHOLD=0.15f`（半屏关闭阈值）语义不同，禁混用。
     */
    const val SHEET_LOW_OVERSHOOT: Float = 0.12f

    val sheetDetents: List<Float> = listOf(SHEET_DETENT_LOW, SHEET_DETENT_MID, SHEET_DETENT_HIGH)

    // ─────────────────────────── 尺寸常数（dp，Compose 侧转 Dp） ───────────────────────────

    /** 卡片圆角 16dp */
    const val CARD_RADIUS_DP: Int = 16

    /** 按钮圆角 20dp */
    const val BUTTON_RADIUS_DP: Int = 20

    /** 气泡圆角 12dp */
    const val BUBBLE_RADIUS_DP: Int = 12

    /** Sheet 顶部圆角 20dp */
    const val SHEET_RADIUS_DP: Int = 20

    /** 金杠（拖拽指示器）宽 / 高 */
    const val SHEET_GRABBER_WIDTH_DP: Int = 40
    const val SHEET_GRABBER_HEIGHT_DP: Int = 4

    /** 气泡与原字间距 8dp（交互铁律：原文上方 8dp） */
    const val BUBBLE_GAP_DP: Int = 8

    /** 气泡最大宽 = 屏宽 70% */
    const val BUBBLE_MAX_WIDTH_RATIO: Float = 0.70f

    /** 气泡尖角宽 / 高 */
    const val BUBBLE_ARROW_WIDTH_DP: Int = 12
    const val BUBBLE_ARROW_HEIGHT_DP: Int = 8

    /** 性能红线：单帧预算 16ms（60fps 不掉帧） */
    const val FRAME_BUDGET_MS: Long = 16L

    /** 组件模型构建 / 状态解析 bench 预算（单帧内留出绘制余量） */
    const val MODEL_BUDGET_MS: Long = 4L

    /**
     * 翻页输入节流窗（ms）：音量键连点 / 长按重复 / 鼠标滚轮共用同一节奏；
     * 动画整定完成前不叠下一页，避免 fling 未收住时连翻多页。250ms 快翻不迟钝、连发不连翻。
     */
    const val PAGE_TURN_THROTTLE_MS: Int = 250

    // ─────────────────────────── 圆角 / 间距阶梯（dp，等值替换用；只加不改） ───────────────────────────

    /** 胶囊 50dp：药丸按钮、开关槽、圆角槽 */
    const val PILL_RADIUS_DP: Int = 50
    /** 滑块拇指 6dp */
    const val THUMB_RADIUS_DP: Int = 6
    /** 标签 10dp */
    const val TAG_RADIUS_DP: Int = 10
    /** Toast 14dp */
    const val TOAST_RADIUS_DP: Int = 14
    /** Chip 4dp */
    const val CHIP_RADIUS_DP: Int = 4
    /** 发丝描边 1dp */
    const val BORDER_WIDTH_DP: Int = 1

    const val SPACE_XS_DP: Int = 2
    const val SPACE_SM_DP: Int = 4
    const val SPACE_MD_DP: Int = 8
    /** 间距阶梯 12dp（阶梯档）；卡片与卡片的横纵间隔取卡片域 [CardTokens.cardGap]，语义见彼处注释。 */
    const val SPACE_LG_DP: Int = 12
    const val SPACE_XL_DP: Int = 16

    /**
     * 区块间距 sp_24 = 24dp（裁定 2026-12-13 §二.4）：只用于区块与区块之间——页眉 ↔ 栅格、
     * 栅格 ↔ 底栏等版式呼吸位。禁止当卡片行距用：24 若当成卡间距，一屏少显示整整一行卡片。
     * 卡与卡之间恒为 12dp 双轴（[CardTokens.cardGap]）；这两个值语义分离，不许互相借用或合并。
     */
    const val SPACE_2XL_DP: Int = 24
}
