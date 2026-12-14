package io.legado.app.ui.main.splash

import io.legado.app.ui.splash.contract.SplashParams
import kotlin.math.cos
import kotlin.math.sin

/**
 * X40 开场动画 · 固定时间线编排控制器（纯 JVM；不持协程作用域、不注册监听 / 生命周期回调）。
 *
 * 〔口径 · 固定 2.8s 时间线，不用弹簧静止推进〕
 * 阶段边界全部来自契约单源 [SplashParams]（切片-01 逐字）：
 *  DROP(0–400 墨滴坠落) → BURST(400–700 炸裂 40–50 粒 / 半径 60dp) →
 *  HOVER(700–850 悬停 0.3s) → GATHER(850–1000 加速回聚成竖排「落 / 文」) →
 *  GOLD(1000–1500 金粉 60–80 粒飘 0.5s) → HILL(1200–1600 远山) →
 *  SWEEP(1400–1800 暖金线扫过) → FADE(2200–2800 整体淡出 600ms)。
 *  2.8s 到点必进书架，不等待后台引擎初始化（切片-01:89）。
 *
 * 〔确定性〕粒子方向 / 粒幅 / 形态 / 吸附槽位全部由固定种子 LCG 在构造期生成，
 *  同规格同 dt 序列两次推进可逐粒复算；不读设备熵、不读系统墙钟之外的任何 IO。
 *
 * 〔坏帧兜底〕dt ≤0 / NaN / 负值视为坏帧：时钟不倒扣、位置不回跳，原样保留上一帧快照。
 */
class X40SplashController(
    /** 发射种子：固定值保证两批粒子可逐粒复算，不读设备熵。 */
    private val seed: Int = DEFAULT_SEED,
) {

    /** 编排阶段（按 elapsedMs 落档；供单测与调试回查，渲染层只取快照数值）。 */
    enum class Stage { DROP, BURST, HOVER, GATHER, GOLD, HILL, SWEEP, FADE }

    /** 单粒快照：位置 px、归一 alpha、粒幅系数、形态（0 圆粒 / 1 飞白细丝 / 2 大块溅墨）、旋转弧度。 */
    data class Particle(
        val x: Float,
        val y: Float,
        val alpha: Float,
        val size: Float,
        val kind: Int,
        val rotation: Float,
    )

    /** 渲染层整帧快照（只读；不暴露可变内部表）。 */
    data class Snapshot(
        val elapsedMs: Long,
        val dropVisible: Boolean,
        val dropY: Float,
        val ink: List<Particle>,
        val gold: List<Particle>,
        val luoAlpha: Float,
        val wenAlpha: Float,
        val glyphInk: Float,
        val hillAlpha: Float,
        val mistShift: Float,
        val sweep: Float,
        val goldDot: Boolean,
        val sloganAlpha: Float,
        val fade: Float,
    )

    private var boundsW: Float = 0f
    private var boundsH: Float = 0f
    private var density: Float = 1f

    private var elapsedMs: Long = 0L
    private var finished: Boolean = false
    private var finishRequested: Boolean = false

    private val rng = SeededSplashRng(seed.toLong())

    /** 墨屑描述子：方向角 / 粒幅 / 形态 / 自旋 / 吸附槽位（0 落、1 文）/ 悬停漂移相位。 */
    private class InkSpec(
        val angle: Float,
        val energy: Float,
        val kind: Int,
        val spin: Float,
        val slot: Int,
        val driftPhase: Float,
    )

    /** 金粉描述子：方向角 / 速率系数 / 粒幅 / 漂移相位。 */
    private class GoldSpec(
        val angle: Float,
        val speed: Float,
        val size: Float,
        val driftPhase: Float,
    )

    private val inkSpecs: List<InkSpec> = buildInkSpecs()
    private val goldSpecs: List<GoldSpec> = buildGoldSpecs()

    /**
     * 视口尺寸变更（px）：边界落档；非法尺寸（≤0 / 非有限密度）沿用旧边界，不抛穿透。
     */
    fun resize(width: Int, height: Int, density: Float) {
        if (width <= 0 || height <= 0) return
        if (!density.isFinite() || density <= 0f) return
        boundsW = width.toFloat()
        boundsH = height.toFloat()
        this.density = density
    }

    /** 用户点击 / 滑动打断：立即收口直进主界面，不等时间线走完、不等粒子排空。 */
    fun requestFinish() {
        finishRequested = true
    }

    /** 是否可收口：打断请求优先；否则时钟走完 [SplashParams.TOTAL_MS] 强制收口。 */
    val isDone: Boolean
        get() = finished || finishRequested || elapsedMs >= SplashParams.TOTAL_MS

    /**
     * 推进一帧。
     *
     * @param dtSec 步长（秒）；≤0 / 非有限视为坏帧，时钟不倒扣、粒子不倒退。
     */
    fun step(dtSec: Double) {
        if (finished) return
        val dt = if (dtSec.isFinite() && dtSec > 0.0) dtSec.coerceAtMost(MAX_DT_SEC) else 0.0
        if (dt <= 0.0) return
        elapsedMs = (elapsedMs + (dt * 1000.0).toLong()).coerceAtMost(SplashParams.TOTAL_MS.toLong())
    }

    /** 退出清理：在场表随快照自然弃置；控制器不持监听 / 作用域，无常驻开销可卸。 */
    fun dispose() {
        finished = true
        finishRequested = true
    }

    /** 当前阶段（供单测 / 调试回查；渲染层不依赖阶段分支）。 */
    val stage: Stage
        get() = when {
            elapsedMs >= SplashParams.FADE_START_MS -> Stage.FADE
            elapsedMs >= SplashParams.SWEEP_START_MS -> Stage.SWEEP
            elapsedMs >= SplashParams.HILL_START_MS -> Stage.HILL
            elapsedMs >= SplashParams.GATHER_END_MS -> Stage.GOLD
            elapsedMs >= SplashParams.HOVER_END_MS -> Stage.GATHER
            elapsedMs >= SplashParams.BURST_END_MS -> Stage.HOVER
            elapsedMs >= SplashParams.DROP_END_MS -> Stage.BURST
            else -> Stage.DROP
        }

    /** 渲染快照：所有位置由 elapsedMs 闭式推导，不做跨帧累加，坏帧可复算。 */
    fun snapshot(): Snapshot {
        val w = boundsW
        val h = boundsH
        val t = elapsedMs
        val cx = w / 2f
        val cy = h / 2f

        // —— 墨滴坠落（0–400ms）：重力加速，先慢后快 ——
        val dropVisible = t < SplashParams.DROP_END_MS && w > 0f
        val dropProgress = if (dropVisible) {
            (t.toFloat() / SplashParams.DROP_END_MS).coerceIn(0f, 1f)
        } else 0f
        // 起手在画面上方 -12% 屏高，触底落视口中心；位移按平方增长 = 重力加速感。
        val dropY = if (dropVisible) {
            val startY = -h * 0.12f
            startY + (cy - startY) * dropProgress * dropProgress
        } else 0f

        // —— 墨屑：炸裂 → 悬停 → 回聚 ——
        val ink = inkSpecs.map { spec -> inkParticle(spec, t, cx, cy, h) }

        // —— 金粉：1000ms 炸开，飘 0.5s 衰减到 0 ——
        val gold = goldSpecs.map { spec -> goldParticle(spec, t, cx, cy, w) }

        // —— 字面渗出：落先出、文后凝；0.4s 内由水渍凝成浓墨 ——
        val luoReveal = progress(SplashParams.HOVER_END_MS, SplashParams.GATHER_END_MS, t)
        val wenReveal = progress(900L, SplashParams.GATHER_END_MS, t)
        // 山最先淡出；落次之；文捺最后消失（切片-01:65）。
        val hillFade = 1f - progress(SplashParams.FADE_START_MS, SplashParams.FADE_START_MS + 300L, t)
        val luoFade = 1f - progress(2300L, SplashParams.TOTAL_MS.toLong(), t)
        val wenFade = 1f - progress(2400L, SplashParams.TOTAL_MS.toLong(), t)

        val hillAlpha = hillLevel(t) * hillFade
        val luoAlpha = luoReveal * luoFade
        val wenAlpha = wenReveal * wenFade
        val glyphInk = maxOf(luoAlpha, wenAlpha)

        // 山腰雾气：半透明白带左右缓慢飘动。
        val mistShift = if (w > 0f) {
            sin(t / MIST_DRIFT_PERIOD_MS.toDouble()).toFloat() * w * 0.03f
        } else 0f

        // —— 暖金线扫过：1400–1800ms，带轻微顿挫；到位后收成一粒金点 ——
        val sweep = progress(SplashParams.SWEEP_START_MS, SplashParams.SWEEP_END_MS, t)
        val goldDot = sweep >= 1f

        // —— 落款：1800ms 起淡入 400ms ——
        val sloganAlpha = progress(SplashParams.SLOGAN_MS, SplashParams.SLOGAN_MS + 400L, t) *
            (1f - progress(2300L, SplashParams.TOTAL_MS.toLong(), t))

        return Snapshot(
            elapsedMs = t,
            dropVisible = dropVisible,
            dropY = dropY,
            ink = ink,
            gold = gold,
            luoAlpha = luoAlpha,
            wenAlpha = wenAlpha,
            glyphInk = glyphInk,
            hillAlpha = hillAlpha,
            mistShift = mistShift,
            sweep = sweep,
            goldDot = goldDot,
            sloganAlpha = sloganAlpha,
            fade = 1f - progress(SplashParams.FADE_START_MS, SplashParams.TOTAL_MS.toLong(), t),
        )
    }

    // —— 墨屑单粒闭式推导 ——

    private fun inkParticle(spec: InkSpec, t: Long, cx: Float, cy: Float, h: Float): Particle {
        if (t < SplashParams.DROP_END_MS) {
            return Particle(0f, 0f, 0f, spec.energy, spec.kind, spec.spin)
        }
        val maxRadius = SplashParams.BURST_RADIUS_DP * density
        val cosA = cos(spec.angle)
        val sinA = sin(spec.angle)

        // 炸裂段 400–700：半径 easeOut 外扩到 60dp 上限；粒幅只走能量系数，不放大径向半径。
        if (t < SplashParams.BURST_END_MS) {
            val p = progress(SplashParams.DROP_END_MS, SplashParams.BURST_END_MS, t)
            val r = maxRadius * easeOut(p)
            return Particle(
                x = cx + cosA * r,
                y = cy + sinA * r,
                alpha = 1f,
                size = spec.energy,
                kind = spec.kind,
                rotation = spec.spin * p,
            )
        }

        // 悬停段 700–850：末端位置上下左右轻飘，不继续外扩。
        val endR = maxRadius
        val hoverX = cx + cosA * endR
        val hoverY = cy + sinA * endR
        if (t < SplashParams.HOVER_END_MS) {
            val drift = sin((t + spec.driftPhase * 300L) / 180.0).toFloat() * HOVER_DRIFT_PX
            return Particle(
                x = hoverX + drift * cosA,
                y = hoverY + drift * sinA,
                alpha = 0.9f,
                size = spec.energy,
                kind = spec.kind,
                rotation = spec.spin,
            )
        }

        // 回聚段 850–1000：加速吸入两字槽位，边吸边融合。
        if (t < SplashParams.GATHER_END_MS) {
            val q = progress(SplashParams.HOVER_END_MS, SplashParams.GATHER_END_MS, t)
            val anchor = gatherAnchor(spec.slot, cx, h)
            val suction = easeIn(q)
            return Particle(
                x = lerp(hoverX, anchor.first, suction),
                y = lerp(hoverY, anchor.second, suction),
                alpha = 1f - 0.6f * q,
                size = spec.energy,
                kind = spec.kind,
                rotation = spec.spin * (1f + q),
            )
        }

        // 成字后墨屑被字面吸收，淡出在场表。
        return Particle(anchorX(spec.slot, cx), anchorY(spec.slot, h), 0f, spec.energy, spec.kind, spec.spin)
    }

    /** 吸附槽位：0 → 「落」（上），1 → 「文」（下），竖排居中。 */
    private fun gatherAnchor(slot: Int, cx: Float, h: Float): Pair<Float, Float> =
        anchorX(slot, cx) to anchorY(slot, h)

    private fun anchorX(slot: Int, cx: Float): Float = cx

    private fun anchorY(slot: Int, h: Float): Float =
        if (slot == 0) h * LUO_Y_FRACTION else h * WEN_Y_FRACTION

    // —— 金粉单粒闭式推导 ——

    private fun goldParticle(spec: GoldSpec, t: Long, cx: Float, cy: Float, w: Float): Particle {
        if (t < SplashParams.GATHER_END_MS || t >= SplashParams.GOLD_END_MS) {
            return Particle(0f, 0f, 0f, spec.size, KIND_DOT, spec.angle)
        }
        val p = progress(SplashParams.GATHER_END_MS, SplashParams.GOLD_END_MS, t)
        val maxR = minOf(w, boundsH) * GOLD_RADIUS_FRACTION * spec.speed
        val r = maxR * easeOut(p)
        val drift = sin((t + spec.driftPhase * 400L) / 220.0).toFloat() * GOLD_DRIFT_PX
        return Particle(
            x = cx + cos(spec.angle) * r + drift,
            y = cy + sin(spec.angle) * r * 0.8f - p * GOLD_RISE_PX,
            alpha = 1f - p,
            size = spec.size,
            kind = KIND_DOT,
            rotation = spec.angle,
        )
    }

    // —— 远山浓度 ——

    private fun hillLevel(t: Long): Float {
        if (t < SplashParams.HILL_START_MS) return 0f
        val p = progress(SplashParams.HILL_START_MS, SplashParams.HILL_END_MS, t)
        return SplashParams.HILL_MAX_ALPHA * easeInOut(p)
    }

    // —— 描述子生成（固定种子 LCG）——

    private fun buildInkSpecs(): List<InkSpec> {
        val count = SplashParams.INK_PARTICLES_DEFAULT
        return List(count) {
            val angle = rng.next() * (Math.PI * 2).toFloat()
            val energy = 0.5f + rng.next() * 0.5f
            val kind = when ((rng.next() * 3).toInt()) {
                1 -> KIND_THREAD
                2 -> KIND_SPLAT
                else -> KIND_DOT
            }
            val spin = (rng.next() - 0.5f) * SPIN_RANGE
            val slot = if (rng.next() < 0.5f) 0 else 1
            InkSpec(angle, energy, kind, spin, slot, rng.next())
        }
    }

    private fun buildGoldSpecs(): List<GoldSpec> {
        val count = SplashParams.GOLD_PARTICLES_DEFAULT
        return List(count) {
            GoldSpec(
                angle = rng.next() * (Math.PI * 2).toFloat(),
                speed = 0.7f + rng.next() * 0.3f,
                size = 0.5f + rng.next() * 0.5f,
                driftPhase = rng.next(),
            )
        }
    }

    // —— 纯函数工具 ——

    private fun progress(start: Long, end: Long, t: Long): Float {
        if (t <= start) return 0f
        if (t >= end) return 1f
        return ((t - start).toFloat() / (end - start).toFloat()).coerceIn(0f, 1f)
    }

    private fun easeIn(t: Float): Float = t * t

    private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)

    private fun easeInOut(t: Float): Float = t * t * (3f - 2f * t)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private companion object {
        const val DEFAULT_SEED: Int = 0x13579

        /** 单帧步长上限（秒）：坏帧 / 掉帧步长钳到 50ms，时钟不被一帧扣光。 */
        const val MAX_DT_SEC: Double = 0.05

        /** 墨屑形态：圆粒 / 飞白细丝 / 大块溅墨。 */
        const val KIND_DOT: Int = 0
        const val KIND_THREAD: Int = 1
        const val KIND_SPLAT: Int = 2

        /** 「落」「文」竖排锚点相对屏高的位置（上 / 下）。 */
        const val LUO_Y_FRACTION: Float = 0.42f
        const val WEN_Y_FRACTION: Float = 0.58f

        /** 悬停漂移幅度 px；回聚后金粉上升 / 漂移幅度 px。 */
        const val HOVER_DRIFT_PX: Float = 6f
        const val GOLD_DRIFT_PX: Float = 5f
        const val GOLD_RISE_PX: Float = 14f

        /** 金粉最大半径相对短边的比例。 */
        const val GOLD_RADIUS_FRACTION: Float = 0.35f

        /** 自旋幅度弧度。 */
        const val SPIN_RANGE: Float = 1.2f

        /** 雾气左右飘动周期 ms。 */
        const val MIST_DRIFT_PERIOD_MS: Long = 1400L
    }
}

/** 种子化 LCG：固定序列，单测可复算，重组不抖动（与书架 SeededRng 同口径，不跨域依赖）。 */
private class SeededSplashRng(seed: Long) {
    private var state = seed and Long.MAX_VALUE

    fun next(): Float {
        state = (state * 6364136223846793005L + 1442695040888963407L) and Long.MAX_VALUE
        return (state ushr 33).toFloat() / Long.MAX_VALUE.toFloat()
    }
}
