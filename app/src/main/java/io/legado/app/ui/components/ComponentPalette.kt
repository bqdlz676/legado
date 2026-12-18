package io.legado.app.ui.components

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

    /** --color-glow 暖金辉光 rgba(212,165,74,.3) */
    const val COLOR_GLOW: Long = 0x4DD4A54A

    /**
     * 石青（辅助功能色，Toast 提示态专用）。
     * 12 色主 token 之外的唯一增补：规格要求 Toast 三色为 成功暖金 / 失败朱砂 / 提示石青，
     * 石青取传统矿物青的低饱和墨调，不与朱砂、暖金抢视觉。
     */
    const val STONE_BLUE: Long = 0xFF3A6B66

    // ─────────────────────────── 切片-12 画板 InkSlate 预设色增补（12 色主 token 之外，不进 mainTokens） ───────────────────────────

    /**
     * 墨灰（画板预设·墨灰笔）#7F7B6F。
     * 出处：docs/落文-模块契约索引.md §1.3 派生口径——以 [TEXT_TERTIARY] #9B9687 降明度 18%
     * 通道复算（R127 G123 B111）；画板默认笔迹色，灰调中性，不与正文墨色 [TEXT_PRIMARY] 撞色。
     */
    const val INK_GRAY: Long = 0xFF7F7B6F

    /**
     * 花青（画板预设·花青笔）#46746F。
     * 出处：§1.3 派生口径——以 [STONE_BLUE] #3A6B66 提明度 6% 通道复算（R70 G116 B111）；
     * 保持青绿、忌偏蓝紫，与石青预设拆分为两支独立语义色，不再就近复用同一青。
     */
    const val INDIGO: Long = 0xFF46746F

    /**
     * 藤黄（画板预设·藤黄笔）#997B30。
     * 出处：§1.3 派生口径——以 [BRAND_COPPER] #8B6914 提明度 12% 通道复算（R153 G123 B48）；
     * 暖黄不发土，不二次占用 [BRAND_GOLD]（暖金预设已归该色）。
     */
    const val GAMBOGE: Long = 0xFF997B30

    // ─────────────────────────── 切片-07 绢帛军图地貌三配色（12 色外规格增补，不进 mainTokens） ───────────────────────────

    /** 绢帛军图 · 地形主色：深沉绢帛底色（偏暖黑）#1C1A14。回放 / 沙盘地形暗底与谷底过渡中段取用。 */
    const val SILK_BASE: Long = 0xFF1C1A14

    /** 绢帛军图 · 山顶受光面：米褐 #B8A88A。地形 Lambert 受光系数最高一档取此色。 */
    const val SUMMIT_BEIGE: Long = 0xFFB8A88A

    /** 绢帛军图 · 谷底阴影面：青灰 #3A4048。地形背光 / 谷底最低一档取此色。 */
    const val VALLEY_SLATE: Long = 0xFF3A4048

    /**
     * 夜读参考页底（暗色档混色目标底色）#12100E。
     * 12 色主 token 之外的辅助增补：仅用于高亮带 DARK 档向暗底混色与亮度对账，
     * 不进 [mainTokens]；真机皮肤底色接入后随 D23 颜色单源回填复算。
     */
    const val BG_PAGE_DARK: Long = 0xFF12100E

    /**
     * 夜读参考正文浅墨（暗色档浅字对账色）#E8E2D6。
     * 12 色主 token 之外的辅助增补；与 [BG_PAGE_DARK] 成对，不进 [mainTokens]。
     */
    const val TEXT_PRIMARY_DARK: Long = 0xFFE8E2D6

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

    /**
     * 翻页掀角 400ms（切片-15：掀角 400ms，配 [PAGE_TURN_EASING] 0.4,0,0.2,1）。
     * 与 [DURATION_PAGE] 语义分离：350ms 是页面 / 槽位转场档，400ms 是阅读页纸张掀角档；
     * 既有转场仍走 350ms，本档只接翻页掀起动画，不就地改值破既有转场。
     */
    const val DURATION_PAGE_TURN: Int = 400

    /** 遮罩淡入淡出 200ms */
    const val DURATION_MASK: Int = 200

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
