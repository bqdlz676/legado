package io.legado.app.ui.components

import kotlin.math.roundToInt

/**
 * S-10 书架页 · 视觉参数单源（平台无关层，纯数值）。
 *
 * 〔为什么参数集中在一处〕
 * 书名 / 作者注字号、进度竖线色、卡片倾角、氛围粒子上下限、阴影模糊半径与透明度，
 * 来自 `docs/落文-规格切片/切片-10-书架页.md` 第 8、9、22 行与
 * `docs/锚点/S-10-书架页.md` 参数表；进度竖线宽出自 `切片-25-卡片设计规格.md:19`（2dp）。
 * 集中单点定义是为了：
 *  1. 将来接入书架卡片渲染时，Composable / 绘制代码只允许引用本表，不得在页面里
 *     另写字号、线宽、倾角、粒子数或色值，避免渲染层、既有 token 副本、单测三处
 *     口径漂移；
 *  2. 单测可对确定输入断言确定输出（如进度 0.5 × 卡高 200dp → 线长 100dp）；
 *  3. 后续调参只改这一处，改动可被 grep 回证与单测同时兜住。
 *
 * 〔为什么用纯函数 / 纯数值〕
 * [progressLineHeight]、[particleCount]、[cardTiltDegrees] 只接收并返回
 * Double / Float / Int，不调用任何 Android API（dp/sp 换算、Paint、Canvas、
 * Resources），也不依赖 Compose 运行时或资源加载，普通 JVM 单测可直接运行断言；
 * sp/dp ↔ px 的单位换算留给将来渲染层接入时自行完成。
 *
 * 〔颜色口径〕
 * 全部颜色只引用既有单源 [ComponentPalette]：书名墨色 TEXT_PRIMARY、
 * 作者注石青 STONE_BLUE（裁定 §二.2、切片-25:19，与书架卡作者行同色）、
 * 进度字云灰 TEXT_TERTIARY（裁定 §二.3）、进度竖线朱砂 TEXT_ACCENT；阴影暖金由
 * [ComponentPalette.BRAND_GOLD] 派生（RGB 位取自金 token，高位 alpha 按
 * [SHADOW_ALPHA] 重算），本文件不写任何十六进制色值（锚点卡判据 1）。
 *
 * 〔粒子保底为什么不能一味减半〕
 * 对齐 `docs/立项-补条款-第二批.md` 条文 1.2（L2 运行时帧率掉线档）：二级掉线时
 * 装饰粒子密度减半，一级掉线再停悬浮微粒；削减只动装饰层与渲染粒度，不碰排版。
 * 但切片-10 原文给定氛围粒子下限 15 粒，这是卡片下方氛围层在竖排卡片流里仍可见的
 * 视觉底线：若把上限 20 直接减半到 10，低于切片下限，氛围层在屏幕上近乎消失，等于
 * 在二级档就提前执行了一级档「停微粒」的动作，与 1.2 的两级阶梯矛盾，也击穿了切片
 * 给定的数量区间。因此 [particleCount] 在减半后仍按 15 保底：降级优先削减数量上限，
 * 不允许击穿原文下限；真到一级掉线，再由渲染层整体关闭微粒层，不在本函数内二次削减。
 */
object ShelfParams {

    // ── 切片-10 原文参数（锚点卡参数表；单位不许自创） ──

    /** 书名档 · 两列 22sp（裁定 2026-12-13 §二.1；切片-10:8「竖排书名 22sp 墨色加粗」）。 */
    const val TITLE_SP_TWO_COL: Double = 22.0

    /** 书名档 · 三列 18sp（裁定 §二.1：三列内宽只剩四十来 dp，22sp 折行会顶乱卡片高度）。 */
    const val TITLE_SP_THREE_COL: Double = 18.0

    /** 两列档书名字号（保留旧名守卫；取值即 [TITLE_SP_TWO_COL]，渲染层书名统一走 [bookTitleSp]）。 */
    const val TITLE_FONT_SIZE_SP: Double = TITLE_SP_TWO_COL

    /** 书名字重：加粗（true = 加粗；渲染层接入时映射到对应字重） */
    const val TITLE_BOLD: Boolean = true

    /** 书名颜色：墨色，取 [ComponentPalette.TEXT_PRIMARY]，不写 hex */
    val titleColor: Long get() = ComponentPalette.TEXT_PRIMARY

    /** 作者 / 注疏 11sp（切片-10:9：字号取 11sp；颜色石青，见 [authorColor]）。 */
    const val AUTHOR_FONT_SIZE_SP: Double = 11.0

    /**
     * 作者注颜色：石青 #3A6B66，取 [ComponentPalette.STONE_BLUE]，不写 hex。
     * 与书架卡作者行（ShelfTokens.stoneBlue；裁定 §二.2、切片-25:19）同源同值；
     * 旧版误挂云灰 TEXT_TERTIARY，2026-12-16 收口到石青单源，消除同名语义双源。
     */
    val authorColor: Long get() = ComponentPalette.STONE_BLUE

    /** 书架卡进度字 11sp（裁定 §二.3：字号取大的一档，墨水屏 10sp 已接近可读下限）。 */
    const val PROGRESS_FONT_SIZE_SP: Double = 11.0

    /** 进度字颜色：云灰 #9B9687，取 [ComponentPalette.TEXT_TERTIARY]，不写 hex（裁定 §二.3）。
     *  古铜 [ComponentPalette.BRAND_COPPER] 只留给「在读 / 置顶」强调态，常规态不铺暖色。 */
    val progressColor: Long get() = ComponentPalette.TEXT_TERTIARY

    /**
     * 书架卡片进度竖线宽 2dp（切片-25-卡片设计规格.md:19「右侧朱砂进度竖线 2dp」）。
     * 为什么两个同名常量值不同：本常量属书架卡片域；阅读页右缘正文细线在
     * [VerticalReaderParams.PROGRESS_LINE_WIDTH_DP]（1.0，切片-09:7），是两根不同的线，
     * 规格出处与视觉层级都不同，禁止合并或互相“统一”。切片-10:22 只写「书名右侧一道
     * 朱砂竖线，线长 = 阅读进度比例」，未给宽度，旧注释误引该处，2026-11-26 用户裁决纠正。
     */
    const val PROGRESS_LINE_WIDTH_DP: Double = 2.0

    /** 进度竖线颜色：朱砂，取 [ComponentPalette.TEXT_ACCENT]，不写 hex */
    val progressLineColor: Long get() = ComponentPalette.TEXT_ACCENT

    /** 卡片 3D 前倾 5°（切片-10:22「卡片微微 3D 前倾旋转 5°」；R-S-934 悬浮档） */
    const val CARD_TILT_DEGREES: Double = 5.0

    /** 按下前倾 5°（切片-10:22「触摸卡片：卡片微微 3D 前倾旋转 5°」）；与悬浮同档。 */
    const val CARD_TILT_PRESSED_DEGREES: Double = 5.0

    /** 字号缩放中档阈值 1.3x（R-V-239：三列→两列） */
    const val FONT_SCALE_MID: Double = 1.3

    /** 字号缩放高档阈值 2.0x（R-V-240：单列；R-V-243：作者名隐藏） */
    const val FONT_SCALE_HIGH: Double = 2.0

    /** 点进飞来满屏：进度 1.0 时的放大倍率上限（在 1.0 基础上叠加 85%，飞向满屏的行程观感） */
    const val FLY_IN_SCALE_MAX: Double = 1.85

    /** 氛围粒子下限 15 粒（切片-10:22「15-20 粒极淡金色微粒，缓慢随机飘动」） */
    const val PARTICLE_MIN: Int = 15

    /** 氛围粒子上限 20 粒 */
    const val PARTICLE_MAX: Int = 20

    /** 阴影模糊半径 12dp（切片-10:22「0 0 12px rgba(212,165,74,0.3)」） */
    const val SHADOW_BLUR_DP: Double = 12.0

    /** 阴影透明度 0.3（同切片原文 0.3 阿尔法；非黑灰阴影） */
    const val SHADOW_ALPHA: Double = 0.3

    /**
     * 阴影色：暖金由 [ComponentPalette.BRAND_GOLD] 派生——RGB 位取自金 token，
     * 高位 alpha 按 [SHADOW_ALPHA]（0.3）重算；本函数不内联任何 hex 色值。
     */
    val shadowColor: Long
        get() {
            val rgb = ComponentPalette.BRAND_GOLD and 0xFFFFFFL
            val alpha = (SHADOW_ALPHA * 255.0).roundToInt().toLong()
            return (alpha shl 24) or rgb
        }
}

/**
 * 进度竖线长度（dp）= 阅读进度比例 × 卡片高度 dp。
 *
 * 边界兜底：progress 为 0、负数、大于 1、NaN 时一律夹到 [0,1]，不抛异常、不产生
 * NaN / Infinity；cardHeightDp ≤ 0 时线长记 0。本函数只用 Double / Float，
 * 不含任何 Android 或 Compose 类型。
 */
fun progressLineHeight(progress: Float, cardHeightDp: Double): Double {
    val clamped = when {
        progress.isNaN() -> 0.0f
        progress < 0f -> 0f
        progress > 1f -> 1f
        else -> progress
    }
    val safeHeight = if (cardHeightDp > 0.0) cardHeightDp else 0.0
    return clamped.toDouble() * safeHeight
}

/**
 * 书架卡书名字号（sp）按列数切档（裁定 2026-12-13 §二.1）。
 *
 * 档位：
 *  - ≤2 列：[ShelfParams.TITLE_SP_TWO_COL]（22sp）——两列卡片内宽充足，保留竖排大标题气派；
 *  - ≥3 列：[ShelfParams.TITLE_SP_THREE_COL]（18sp）——三列内宽只剩四十来 dp，22sp 折行会顶乱卡片高度。
 * 边界兜底：1 列按最近大档取 22sp（单列内宽最大，22sp 放得下）；4 列及以上按最近小档取 18sp；
 * 列数非正（0 / 负数）按 2 列档兜底，不返回 0、不抛异常。纯 Double，不含任何 Android / Compose 类型。
 */
fun bookTitleSp(columns: Int): Double {
    val safe = if (columns <= 0) 2 else columns
    return if (safe <= 2) ShelfParams.TITLE_SP_TWO_COL else ShelfParams.TITLE_SP_THREE_COL
}

/**
 * 书架氛围粒子数，返回值恒落在 [ShelfParams.PARTICLE_MIN, ShelfParams.PARTICLE_MAX]。
 *
 * 档位口径（对齐 S-08 条文 1.2 与补条款第二批 §一.2）：
 *  - qualityLevel ≥ 2：常规档，取上限 [ShelfParams.PARTICLE_MAX]（20 粒）；
 *  - qualityLevel ≤ 1：降级档（L1 低端机静态档 / L2 二级帧率掉线），粒子密度减半；
 *    减半后若低于切片下限 15，按 15 保底——理由见 [ShelfParams] 头部注释：15 粒是
 *    氛围层可见底线，减半不得击穿切片给定区间；一级掉线的「停微粒」由渲染层在更高
 *    档位处理，不在本函数内再次削减。
 */
fun particleCount(qualityLevel: Int): Int {
    val halved = qualityLevel < 2
    val raw = if (halved) ShelfParams.PARTICLE_MAX / 2 else ShelfParams.PARTICLE_MAX
    return raw.coerceAtLeast(ShelfParams.PARTICLE_MIN)
        .coerceAtMost(ShelfParams.PARTICLE_MAX)
}

/** 卡片 3D 前倾角度（度），恒为 5.0（切片-10:22）。 */
fun cardTiltDegrees(): Double = ShelfParams.CARD_TILT_DEGREES

/** 按下前倾角度（度），恒为 5.0（切片-10:22）。 */
fun cardTiltPressedDegrees(): Double = ShelfParams.CARD_TILT_PRESSED_DEGREES

/**
 * 书架栅格列数（字号缩放档位 + 屏宽双因子，纯函数）。
 *
 * 口径：
 *  - fontScale ≥ 2.0（R-V-240/243）：单列，封面缩小、辅助行折叠；
 *  - 1.3 ≤ fontScale < 2.0（R-V-239）：两列，列数减一档；
 *  - < 1.3：按屏宽档，≥360dp 三列、<360dp 两列（R-V-1386）。
 * fontScale 非数值 / NaN 回落 1.0 兜底，不抛异常。
 */
fun shelfColumnCount(fontScale: Float, screenWidthDp: Int): Int {
    val scale = if (fontScale.isNaN()) 1.0f else fontScale
    return when {
        scale >= ShelfParams.FONT_SCALE_HIGH -> 1
        scale >= ShelfParams.FONT_SCALE_MID -> 2
        screenWidthDp >= 360 -> 3
        else -> 2
    }
}

/** 2.0x 高档下作者行是否隐藏（R-V-243：作者名信息优先级最低，高档折叠）。 */
fun authorRowHidden(fontScale: Float): Boolean =
    !fontScale.isNaN() && fontScale >= ShelfParams.FONT_SCALE_HIGH

/**
 * 点进飞来放大倍率：进度 0→1 线性抬到 [ShelfParams.FLY_IN_SCALE_MAX]，夹紧在 [1, 上限]。
 * 纯数值：渲染层把返回值交给 graphicsLayer scaleX/scaleY，不在此碰 Compose 类型。
 */
fun flyInScale(progress: Float): Float {
    val p = when {
        progress.isNaN() -> 0f
        progress < 0f -> 0f
        progress > 1f -> 1f
        else -> progress
    }
    return (1.0 + p * (ShelfParams.FLY_IN_SCALE_MAX - 1.0)).toFloat()
}
