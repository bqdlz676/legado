package io.legado.app.ui.components.motion

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.motion.contract.MotionSpec

/**
 * 落文 · 统一动效规格档（E2）。
 *
 * 为什么收口：此前书架 / 搜索 / 阅读页 / 卡片 / 星图各处各自写 `spring(...)` 裸参数，
 * 同一「按下」动作出现 0.55/400、0.55/360、0.55/200、0.80/360、0.34/380 五套阻尼刚度
 * （盘点见 `docs/研究/接线/接线-E2.md`），纸感不一致。本对象是 Compose 层取曲线的唯一
 * 命名出处：组件只引用 [InkMotion] 下具名规格，不再手填 stiffness / dampingRatio / 时长。
 *
 * 纸感口径（用户原话）：spring 不是「到处加弹跳」，而是宣纸被墨点压下去再回弹——有阻尼、
 * 有惯性、回位不僵。欠阻尼只留给浮起 / 转场这类大行程；按下反馈走近临界阻尼，不留可见
 * 过冲，且必须在下一帧就位，不等动画编排。
 *
 * 数值来源：能复用冻结 token 的一律转发 [ComponentPalette] / [InkTokens]，不新造数值；
 * 合同层 [MotionSpec] 的推定档在下方注释中标 [待拍板]。reduce-motion 由调用方透传布尔，
 * 弹簧退化为近瞬时档（刚度拉满、临界阻尼），与合同层 `springSpecFor` 同口径。
 */
object InkMotion {

    // ─────────────────────────────────────────────────────────────────────
    // press · 按下回弹（所有可点元素的形状 / 倾角反馈）
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 按下回弹弹簧：刚度 400 / 阻尼比 0.85（近临界阻尼）。
     *
     * 为什么是这个值：按压是小行程（倾角几度、缩放几个百分点），手一松就要回正；0.85
     * 阻尼只留一丝回弹，不会像 MediumBouncy(0.55) 那样把卡片弹得晃一下。刚度 400 保证
     * 回位跟手，不拖泥带水。数值沿用合同层 [MotionSpec.PRESS]（工程推定，[待拍板]）。
     *
     * 用途：卡片 / 按钮按下时的倾角、微缩放等形状反馈；泛色透明度不要走本弹簧，走
     * [pressFadeTween]（透明度是均匀过渡，弹簧过冲会让朱砂泛色一闪一闪）。
     */
    fun <T> pressSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else MotionSpec.PRESS.dampingRatio,
            stiffness = if (reduceMotion) 1000f else MotionSpec.PRESS.stiffness,
        )

    /**
     * 按下泛色微过渡：120ms，卡片入场减速曲线。
     *
     * 为什么是 tween 不是 spring：朱砂覆盖层透明度 0→8% 是纯数值淡入，没有物理惯性可言；
     * 固定 120ms（[ComponentPalette.DURATION_MICRO]）与全站微交互档对齐，抬起回落同路径。
     * 反馈本身在按下当帧就把目标值置位，动画只负责收尾，不阻塞点击响应。
     *
     * @param reduceMotion 系统减少动效档：为真时时长压到 0、泛色当帧落定，不留微过渡。
     */
    fun pressFadeTween(reduceMotion: Boolean = false): TweenSpec<Float> =
        tween(
            durationMillis = if (reduceMotion) 0 else ComponentPalette.DURATION_MICRO,
            easing = ComponentTokens.cardEnterEasing,
        )

    // ─────────────────────────────────────────────────────────────────────
    // lift · 浮起（长按 / 拖拽 / 卡片离纸抬起）
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 浮起弹簧：刚度 300 / 阻尼比 0.75（轻度欠阻尼，留一点上浮惯性）。
     *
     * 为什么是这个值：浮起比按压行程大（ elevation / 位移十几 dp），需要看得见的「离纸」
     * 惯性，但又不能像气泡(0.55/300)那样明显 overshoot。0.75 阻尼 / 300 刚度介于按压
     * 档与半屏档之间。[待拍板]：规格原文未给浮起弹簧数值，为本批工程推定；落地后按真机
     * 手感回调。
     *
     * 用途：长按卡片抬起、拖拽跟随、悬浮态 elevation / 位移；已点按回弹请用 [pressSpring]。
     */
    fun <T> liftSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else 0.75f,
            stiffness = if (reduceMotion) 1000f else 300f,
        )

    // ─────────────────────────────────────────────────────────────────────
    // reveal · 出现（列表项 / 卡片进场，错峰）
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 错峰浮入弹簧：刚度 360 / 阻尼比 0.80（减速入、稳落不晃）。
     *
     * 为什么是这个值：进场元素带文字，过冲会让字边来回抖；0.80 阻尼几乎临界，360 刚度
     * 让落定干净。数值复用冻结 token [ComponentPalette.REVEAL_SPRING_STIFFNESS] /
     * [ComponentPalette.REVEAL_SPRING_DAMPING]。错峰延迟不在本规格内，由调用方按顺位
     * 编排 delay（与既有 stagger 口径一致）。
     */
    fun <T> revealSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else ComponentPalette.REVEAL_SPRING_DAMPING,
            stiffness = if (reduceMotion) 1000f else ComponentPalette.REVEAL_SPRING_STIFFNESS,
        )

    /**
     * 条目浮入补间：350ms，cubic-bezier(.22,.61,.36,1) 减速入。
     *
     * 为什么保留一条 tween 档：懒列表错峰进场依赖每条固定时长做可预测的编排（追加页、
     * 回收复用都按 350ms 对齐）；弹簧无固定时长，滚动回收时容易出现半程残留。需要物理
     * 惯性的进场场景用 [revealSpring]，列表逐条浮入用本档。
     *
     * @param delayMillis 顺位错峰延迟（ms）；reduce-motion 下延迟一并取消。
     * @param reduceMotion 系统减少动效档：为真时时长与延迟压到 0，条目同帧落定。
     */
    fun revealTween(delayMillis: Int = 0, reduceMotion: Boolean = false): TweenSpec<Float> =
        tween(
            durationMillis = if (reduceMotion) 0 else ComponentPalette.DURATION_PAGE,
            delayMillis = if (reduceMotion) 0 else delayMillis,
            easing = ComponentTokens.cardEnterEasing,
        )

    // ─────────────────────────────────────────────────────────────────────
    // sheet · 半屏 / 底栏进出
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 面板进出弹簧：刚度 320 / 阻尼比 0.72（对称进出，轻微回弹）。
     *
     * 为什么是这个值：半屏 / 底栏是整段大行程升起落下，刚度比进场档软一档，0.72 阻尼
     * 允许贴底时轻微回弹，像绢帛落回桌面。数值复用冻结 token
     * [ComponentPalette.SHEET_SPRING_STIFFNESS] / [ComponentPalette.SHEET_SPRING_DAMPING]，
     * 与合同层 [MotionSpec.SHEET] 同值。
     */
    fun <T> sheetSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else ComponentPalette.SHEET_SPRING_DAMPING,
            stiffness = if (reduceMotion) 1000f else ComponentPalette.SHEET_SPRING_STIFFNESS,
        )

    // ─────────────────────────────────────────────────────────────────────
    // dialog · 对话框入退（旧 EasternTokens.dialogSpring 同值承接）
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 对话框弹簧：刚度 300 / 阻尼比 0.60。
     *
     * 为什么单独一档而不是复用 sheet：旧 `EasternTokens.dialogSpring()` 就是 0.60/300，
     * `rememberSpringEnter` 的默认档一直指向它；收口到本对象时必须同值搬迁，否则全站
     * 进场观感会整体变硬/变软。0.60 比 sheet 的 0.72 更欠阻尼，对话框比半屏多一点回弹。
     */
    fun <T> dialogSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else DIALOG_SPRING_DAMPING,
            stiffness = if (reduceMotion) 1000f else DIALOG_SPRING_STIFFNESS,
        )

    /** 对话框弹簧档参数：与旧 EasternTokens.dialogSpring 逐值一致（0.60 / 300）。 */
    const val DIALOG_SPRING_DAMPING: Float = 0.60f
    const val DIALOG_SPRING_STIFFNESS: Float = 300f

    // ─────────────────────────────────────────────────────────────────────
    // page · 页面转场（翻页 / 掀角 / 点进放大）
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 翻页转场弹簧：刚度 220 / 阻尼比 0.75（行程大、刚度低、留轻微回弹）。
     *
     * 为什么是这个值：翻页掀角是整页尺度的大行程，刚度必须压低，否则像硬纸板翻不动；
     * 0.75 阻尼让页角落回时带一丝纸边回弹。数值复用阅读页冻结 token
     * [InkTokens.PEEL_SPRING_STIFFNESS] / [InkTokens.PEEL_SPRING_DAMPING_RATIO]，
     * 与合同层 [MotionSpec.PAGE] 同值。
     */
    fun <T> pageSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = if (reduceMotion) 1f else InkTokens.PEEL_SPRING_DAMPING_RATIO,
            stiffness = if (reduceMotion) 1000f else InkTokens.PEEL_SPRING_STIFFNESS,
        )

    // ─────────────────────────────────────────────────────────────────────
    // glow · 暖金辉光呼吸
    // ─────────────────────────────────────────────────────────────────────

    /**
     * 辉光呼吸补间：1800ms 慢入慢出，配合调用方的 `infiniteRepeatable(Reverse)` 循环。
     *
     * 为什么是这个值：辉光是氛围层，不能抢交互——周期压到 1.8s、曲线取 FastOutSlowIn，
     * 明暗两端都停得住，不会像 LinearEasing 那样匀速闪烁。规格只管单段曲线；循环次数、
     * 振幅（透明度 / 半径区间）由调用方按所在组件的 token 取。
     *
     * 用途：暖金辉光呼吸、待机微光；粒子长周期飘散不走本档（那是编排时间线，不是呼吸）。
     */
    fun glowBreathTween(): TweenSpec<Float> =
        tween(
            durationMillis = GLOW_BREATH_MS,
            easing = FastOutSlowInEasing,
        )

    /** 辉光呼吸单周期时长（ms）：慢入慢出，氛围层不抢交互。 */
    const val GLOW_BREATH_MS: Int = 1800

    /**
     * 规格名回查（调试 / 日志回源用）：传入本对象导出的 spec，返回登记的中文档名。
     * 未登记返回 null，不抛异常。
     */
    fun labelOf(spec: AnimationSpec<*>): String? = when (spec) {
        is SpringSpec -> when {
            spec.stiffness == MotionSpec.PRESS.stiffness &&
                spec.dampingRatio == MotionSpec.PRESS.dampingRatio -> "press"

            spec.stiffness == ComponentPalette.SHEET_SPRING_STIFFNESS &&
                spec.dampingRatio == ComponentPalette.SHEET_SPRING_DAMPING -> "sheet"

            spec.stiffness == ComponentPalette.REVEAL_SPRING_STIFFNESS &&
                spec.dampingRatio == ComponentPalette.REVEAL_SPRING_DAMPING -> "reveal"

            spec.stiffness == InkTokens.PEEL_SPRING_STIFFNESS &&
                spec.dampingRatio == InkTokens.PEEL_SPRING_DAMPING_RATIO -> "page"

            // 为什么 dialog 排在 lift 之前：两档刚度同为 300，只有阻尼比区分（0.60 对话框 / 0.75 浮起），
            // 先判 dialog 才能不被 lift 抢先命中。
            spec.stiffness == DIALOG_SPRING_STIFFNESS &&
                spec.dampingRatio == DIALOG_SPRING_DAMPING -> "dialog"

            spec.stiffness == 300f && spec.dampingRatio == 0.75f -> "lift"
            else -> null
        }

        is TweenSpec<*> -> when (spec.delay) {
            0 -> if (spec.durationMillis == GLOW_BREATH_MS) "glow" else "pressFade/reveal"
            else -> "reveal"
        }

        else -> null
    }
}
