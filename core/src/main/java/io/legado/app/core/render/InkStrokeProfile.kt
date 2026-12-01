package io.legado.app.core.render

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 墨线笔锋几何内核（纯 JVM，零视觉依赖）。
 *
 * 归属理由：一笔手写感的几何推演——沿路径采样点算笔宽剖面（起笔按压力爬升、
 * 行笔按速度收窄、收笔出锋衰减）、转折处圆角与顿笔加粗、按种子确定性抖动微扰坐标、
 * 尾端收束成尖——全部只吃 Double 标量与二维坐标；上不上屏、用什么墨色与辉光描边、
 * 动画接线一律不在本文件（Canvas 描边与动画另单）。core 侧不 import `android.*` 与
 * `io.legado.app.ui.*`，可被纯 JVM 单测逐点钉死。
 *
 * 〔规格依据〕`docs/落文-设计规格.md` §7.4 笔锋：
 *  - 有压感：`线宽 = base × (0.3 + pressure × 0.7)`；
 *  - 无压感：按速度反推，快扫飞白、缓行顿笔：`w = base × (0.5 + 0.5 / (1 + speed × 0.3))`。
 * 压感 / 时间戳由上层 Bridge 注入，内核不读平台事件。
 *
 * 边界口径（对齐 core 纯净约定：禁 null 兜底、禁裸抛，非法输入进 sealed 结果）：
 *  - 空路径 / 非有限坐标 / 基准宽度 ≤0 / 总长度为零 / 采样上限配置非法 →
 *    [InkStrokeProfileResult.Rejected]，带原因码；
 *  - 单点路径：无对偶方向可算法向与笔锋 → [InkStrokeProfileResult.InsufficientData]；
 *  - 采样数超上限：均匀抽稀保留首尾端点 → [InkStrokeProfileResult.Smoothed]，
 *    如实上报原始点数与保留点数，不静默丢弃；
 *  - 正常推演 → [InkStrokeProfileResult.Sampled]。
 *
 * 确定性：全程不持 `kotlin.random.Random` / `java.util.Random`；抖动坐标由构造种子
 * 驱动的堆内 xorshift 序列派生，同一种子两次跑逐点快照一致。
 */
object InkStrokeProfile {

    /**
     * 推演一笔的笔锋剖面。输入列表不可变，结果为纯数据快照序列（逐采样点位置 / 法向 /
     * 宽度 + 分段折线）。
     *
     * @param points 路径采样点序列；压感与时间戳可逐点缺省（null 走对应兜底模型）。
     * @param seed 抖动种子；同种子复现，异种子发散。
     * @param config 笔宽剖面参数与阈值集中配置；默认值见 [InkStrokeProfileConfig]。
     */
    fun profile(
        points: List<StrokePointInput>,
        seed: Long,
        config: InkStrokeProfileConfig = InkStrokeProfileConfig.Default,
    ): InkStrokeProfileResult {
        // ① 空路径：无点可推演，sealed 返回，不产出空快照兜底。
        if (points.isEmpty()) {
            return InkStrokeProfileResult.Rejected(RejectionReason.EMPTY_PATH)
        }

        // ② 基准宽度 ≤0 或非有限：笔宽剖面无合法尺度，先于坐标判定拒入。
        if (!config.baseWidth.isFinite() || config.baseWidth <= 0.0) {
            return InkStrokeProfileResult.Rejected(RejectionReason.BASE_WIDTH_NON_POSITIVE)
        }

        // ③ 采样上限 <2：抽稀后无法成段，属于配置错误，显式拒入。
        if (config.maxSampleCount < 2) {
            return InkStrokeProfileResult.Rejected(RejectionReason.SAMPLE_LIMIT_INVALID)
        }

        // ④ 非有限坐标 / 压感 / 时间戳：NaN / ±Infinity 会沿长度、速度、宽度链污染整笔，
        //    入口即拒，不进推演。
        if (points.any {
                !it.x.isFinite() || !it.y.isFinite() ||
                    (it.pressure != null && !it.pressure.isFinite()) ||
                    (it.elapsedSeconds != null && !it.elapsedSeconds.isFinite())
            }
        ) {
            return InkStrokeProfileResult.Rejected(RejectionReason.NON_FINITE_INPUT)
        }

        // ⑤ 单点：无对偶方向可算法向、切线与起收笔剖面，显式数据不足态，不兜底成线段。
        if (points.size == 1) {
            return InkStrokeProfileResult.InsufficientData(InsufficientReason.SINGLE_POINT)
        }

        // ⑥ 总长度为零：相邻点全部重合，路径退化成一个点；零长度段无法定义速度与法向。
        val rawLengths = segmentLengths(points, config.zeroLengthEps)
        val totalLength = rawLengths.sum()
        if (totalLength <= config.zeroLengthEps) {
            return InkStrokeProfileResult.Rejected(RejectionReason.ZERO_LENGTH_PATH)
        }

        // ⑦ 采样过密：均匀抽稀到上限并强制保留首尾端点（起收笔剖面依赖端点不丢）；
        //    抽稀是显式策略，不是尾部静默丢弃，原始 / 保留点数随 Smoothed 上报。
        val originalCount = points.size
        val kept = if (originalCount > config.maxSampleCount) {
            decimate(points, config.maxSampleCount)
        } else {
            points
        }
        val keptCount = kept.size

        val profile = buildProfile(kept, totalLength, seed, config)

        return if (originalCount > config.maxSampleCount) {
            InkStrokeProfileResult.Smoothed(
                profile = profile,
                reason = SmoothReason.OVERSAMPLED_DECIMATED,
                originalCount = originalCount,
                keptCount = keptCount,
            )
        } else {
            InkStrokeProfileResult.Sampled(profile)
        }
    }

    // ─────────────────────────── 几何推演 ───────────────────────────

    /** 合成只读剖面：弧长 → 切线 / 法向 → 速度 → 笔宽剖面 → 种子抖动 → 分段折线。 */
    private fun buildProfile(
        points: List<StrokePointInput>,
        totalLength: Double,
        seed: Long,
        config: InkStrokeProfileConfig,
    ): InkStrokeProfile {
        val n = points.size
        val lengths = segmentLengths(points, config.zeroLengthEps)
        val cumArc = cumulativeArc(lengths, totalLength)

        val tangents = tangents(points)
        val speeds = speeds(points, lengths)
        val cornerMask = cornerMask(points, tangents, config.cornerAngleRadians)

        val rng = DeterministicRng(seed)
        val amp = config.jitterAmplitudeRatio * config.baseWidth
        val profilePoints = ArrayList<StrokeProfilePoint>(n)

        for (i in 0 until n) {
            val p = points[i]
            val arcRatio = cumArc[i]
            val tangent = tangents[i]
            val normal = normalOf(tangent)

            val rawWidth = rawWidth(p, speeds[i], config)
            var width = applyOnset(rawWidth, arcRatio, config)
            width = applyRelease(width, arcRatio, config)
            width = applyCornerBoost(width, cornerMask, i, config)
            // 笔宽必须保持正值：尾锋收束到 tipWidthRatio 比例即止，不允许出现 0 / 负宽。
            width = width.coerceAtLeast(config.tipWidthRatio * config.baseWidth)

            // 抖动沿切线 / 法向两个正交方向各叠加一份确定性微扰；振幅按基准宽度比例给，
            // 宽笔抖得略多、细笔抖得略少，避免细锋被抖断。
            val jitterT = (rng.nextUnit() * 2.0 - 1.0) * amp
            val jitterN = (rng.nextUnit() * 2.0 - 1.0) * amp
            val jitteredX = p.x + tangent.tx * jitterT + normal.nx * jitterN
            val jitteredY = p.y + tangent.ty * jitterT + normal.ny * jitterN

            profilePoints.add(
                StrokeProfilePoint(
                    x = jitteredX,
                    y = jitteredY,
                    tangentX = tangent.tx,
                    tangentY = tangent.ty,
                    normalX = normal.nx,
                    normalY = normal.ny,
                    width = width,
                    pressureRatio = pressureRatio(p, speeds[i], config),
                    arcRatio = arcRatio,
                )
            )
        }

        val segments = ArrayList<StrokeProfileSegment>(n - 1)
        for (i in 0 until n - 1) {
            segments.add(
                StrokeProfileSegment(
                    startIndex = i,
                    endIndex = i + 1,
                    length = lengths[i],
                )
            )
        }

        return InkStrokeProfile(
            points = profilePoints,
            segments = segments,
            totalLength = totalLength,
        )
    }

    /** 逐段长度；零长度段记 0，总长度判定在上游统一做，段内不静默合并重合点。 */
    private fun segmentLengths(points: List<StrokePointInput>, eps: Double): List<Double> {
        val out = ArrayList<Double>(points.size - 1)
        for (i in 0 until points.size - 1) {
            val len = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
            out.add(if (len <= eps) 0.0 else len)
        }
        return out
    }

    /** 逐点累计弧长比例 ∈ [0,1]；总长度为零的退化情形在上游已拒，这里不再兜底。 */
    private fun cumulativeArc(lengths: List<Double>, totalLength: Double): List<Double> {
        val out = ArrayList<Double>(lengths.size + 1)
        var acc = 0.0
        out.add(0.0)
        for (len in lengths) {
            acc += len
            out.add(acc / totalLength)
        }
        return out
    }

    /** 逐点单位切线：内部点用中心差分，端点用唯一邻段；零向量退化为 +x 方向。 */
    private fun tangents(points: List<StrokePointInput>): List<UnitDir> {
        val n = points.size
        val out = ArrayList<UnitDir>(n)
        for (i in 0 until n) {
            val dir = when {
                n == 1 -> UnitDir(1.0, 0.0)
                i == 0 -> UnitDir(points[1].x - points[0].x, points[1].y - points[0].y)
                i == n - 1 -> UnitDir(
                    points[n - 1].x - points[n - 2].x,
                    points[n - 1].y - points[n - 2].y,
                )
                else -> UnitDir(
                    points[i + 1].x - points[i - 1].x,
                    points[i + 1].y - points[i - 1].y,
                )
            }
            out.add(dir.normalized())
        }
        return out
    }

    /** 逐点速度（坐标单位 / 秒）：段速度 = 段长 / 时间差；时间戳缺省或倒挂时按参考步长反推。 */
    private fun speeds(points: List<StrokePointInput>, lengths: List<Double>): List<Double> {
        val n = points.size
        val segSpeed = ArrayList<Double>(max(0, n - 1))
        for (i in 0 until n - 1) {
            val a = points[i]
            val b = points[i + 1]
            val dt = if (a.elapsedSeconds != null && b.elapsedSeconds != null) {
                val raw = b.elapsedSeconds!! - a.elapsedSeconds!!
                if (raw > 0.0) raw else REFERENCE_DT
            } else {
                REFERENCE_DT
            }
            segSpeed.add(lengths[i] / dt)
        }
        val out = ArrayList<Double>(n)
        for (i in 0 until n) {
            val speed = when {
                segSpeed.isEmpty() -> 0.0
                i == 0 -> segSpeed[0]
                i == n - 1 -> segSpeed[n - 2]
                else -> (segSpeed[i - 1] + segSpeed[i]) * 0.5
            }
            out.add(speed)
        }
        return out
    }

    /** 转折掩码：内部点入 / 出切线夹角 ≥ 阈值记为顿笔转折点；邻位点记半强过渡位。 */
    private fun cornerMask(
        points: List<StrokePointInput>,
        tangents: List<UnitDir>,
        cornerAngleRadians: Double,
    ): List<CornerSlot> {
        val n = points.size
        val strong = BooleanArray(n)
        for (i in 1 until n - 1) {
            val a = tangents[i - 1]
            val b = tangents[i]
            val cosAngle = (a.tx * b.tx + a.ty * b.ty).coerceIn(-1.0, 1.0)
            val angle = acos(cosAngle)
            strong[i] = angle >= cornerAngleRadians
        }
        val out = ArrayList<CornerSlot>(n)
        for (i in 0 until n) {
            when {
                strong[i] -> out.add(CornerSlot.STRONG)
                (i > 0 && strong[i - 1]) || (i < n - 1 && strong[i + 1]) -> out.add(CornerSlot.NEIGHBOR)
                else -> out.add(CornerSlot.NONE)
            }
        }
        return out
    }

    // ─────────────────────────── 笔宽剖面 ───────────────────────────

    /** 行笔基础宽：有点位压感走压感模型，否则走速度反推模型（对齐规格 §7.4 两条公式）。 */
    private fun rawWidth(p: StrokePointInput, speed: Double, config: InkStrokeProfileConfig): Double {
        val pressure = p.pressure
        return if (pressure != null) {
            val clamped = pressure.coerceIn(0.0, 1.0)
            config.baseWidth * (0.3 + clamped * 0.7)
        } else {
            val safeSpeed = if (speed > 0.0) speed else 0.0
            config.baseWidth * (0.5 + 0.5 / (1.0 + safeSpeed * config.speedScale))
        }
    }

    /** 起笔爬升：首段弧长内宽度从 ONSET_FLOOR 平滑爬到满宽；smoothstep 避免起步突兀折角。 */
    private fun applyOnset(width: Double, arcRatio: Double, config: InkStrokeProfileConfig): Double {
        if (config.onsetRatio <= 0.0 || arcRatio >= config.onsetRatio) return width
        val t = smoothstep(arcRatio / config.onsetRatio)
        return width * (ONSET_FLOOR + (1.0 - ONSET_FLOOR) * t)
    }

    /** 收笔出锋：末段弧长内宽度平滑衰减到 tipWidthRatio 残宽，尾端收束成尖但不归零。 */
    private fun applyRelease(width: Double, arcRatio: Double, config: InkStrokeProfileConfig): Double {
        if (config.releaseRatio <= 0.0 || arcRatio <= 1.0 - config.releaseRatio) return width
        val t = smoothstep((arcRatio - (1.0 - config.releaseRatio)) / config.releaseRatio)
        val factor = config.tipWidthRatio + (1.0 - config.tipWidthRatio) * (1.0 - t)
        return width * factor
    }

    /** 顿笔加粗：转折点满倍率，邻位半倍率过渡；非转折位不动宽度。 */
    private fun applyCornerBoost(
        width: Double,
        mask: List<CornerSlot>,
        index: Int,
        config: InkStrokeProfileConfig,
    ): Double {
        return when (mask[index]) {
            CornerSlot.STRONG -> width * config.cornerBoost
            CornerSlot.NEIGHBOR -> width * (1.0 + (config.cornerBoost - 1.0) * NEIGHBOR_BOOST_RATIO)
            CornerSlot.NONE -> width
        }
    }

    /** 回显给上层的档位：有压感回显归一化压感；无压感回显速度反向档位 ∈ [0,1]，供墨色 / 飞白使用。 */
    private fun pressureRatio(p: StrokePointInput, speed: Double, config: InkStrokeProfileConfig): Double {
        val pressure = p.pressure
        if (pressure != null) return pressure.coerceIn(0.0, 1.0)
        val safeSpeed = if (speed > 0.0) speed else 0.0
        return 1.0 / (1.0 + safeSpeed * config.speedScale)
    }

    /** 均匀抽稀：步长按端点对齐取整，首尾必留；抽稀不改动坐标值。 */
    private fun decimate(input: List<StrokePointInput>, cap: Int): List<StrokePointInput> {
        val n = input.size
        val step = (n - 1).toDouble() / (cap - 1)
        val out = ArrayList<StrokePointInput>(cap)
        for (k in 0 until cap) {
            val idx = min(n - 1, (k * step).toInt())
            out.add(input[idx])
        }
        return out
    }

    /** smoothstep 插值：t 截到 [0,1]，端点斜率为 0，起收笔过渡无折角。 */
    private fun smoothstep(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    /** 单位方向向量；零向量退化为 +x，避免法向除零。 */
    private data class UnitDir(val tx: Double, val ty: Double) {
        fun normalized(): UnitDir {
            val len = hypot(tx, ty)
            if (len <= 1e-12) return UnitDir(1.0, 0.0)
            return UnitDir(tx / len, ty / len)
        }
    }

    /** 左手法向：切线逆时针转 90°；切线已归一，法向天然单位长。 */
    private fun normalOf(tangent: UnitDir): UnitDir = UnitDir(-tangent.ty, tangent.tx)

    /** 转折位枚举：STRONG 转折点 / NEIGHBOR 过渡邻位 / NONE 平直段。 */
    private enum class CornerSlot { STRONG, NEIGHBOR, NONE }

    /** 确定性 xorshift32 序列；只要求序列确定可复现，不要求密码学强度。 */
    private class DeterministicRng(seed: Long) {
        private var state: Long = seed and RNG_STATE_MASK

        fun nextUnit(): Double {
            var s = state
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            s = s and RNG_STATE_MASK
            // 状态撞到 0 会永久卡死，复位到非零初态，保证序列永远可推进。
            if (s == 0L) s = RNG_RESET_NONZERO
            state = s
            return s.toDouble() / (RNG_STATE_MASK.toDouble() + 1.0)
        }
    }

    private companion object {
        /** 参考时间步（秒）：时间戳缺省 / 倒挂时按 60fps 等步长反推速度，测试不绑真实帧率。 */
        const val REFERENCE_DT: Double = 1.0 / 60.0

        /** 起笔爬升段宽度下限占满宽比例；起步不贴零，避免起笔成针尖断点。 */
        const val ONSET_FLOOR: Double = 0.35

        /** 邻位顿笔加粗占满倍率的比例；半强过渡避免转折两侧宽度跳变。 */
        const val NEIGHBOR_BOOST_RATIO: Double = 0.5

        const val RNG_STATE_MASK: Long = 0xFFFFFFFFL
        const val RNG_RESET_NONZERO: Long = 0x9E3779B9L
    }
}

/**
 * 一笔路径的采样点输入（不可变；内核坐标系单位由接线层约定，内核不解释像素 / 逻辑单位）。
 *
 * @param x 点 x 坐标。
 * @param y 点 y 坐标。
 * @param pressure 压感 ∈ [0,1]；null 表示无压感笔（手指 / 鼠标），该点走速度反推模型。
 * @param elapsedSeconds 相对起笔时刻的时间戳（秒）；null 表示无时间戳，速度按参考步长反推。
 */
data class StrokePointInput(
    val x: Double,
    val y: Double,
    val pressure: Double? = null,
    val elapsedSeconds: Double? = null,
)

/**
 * 剖面上单个采样点的只读快照：位置（已叠确定性抖动）/ 单位切线 / 单位法向 / 全宽笔宽。
 *
 * @param x 抖动后 x 坐标。
 * @param y 抖动后 y 坐标。
 * @param tangentX 单位切线 x 分量（路径走向）。
 * @param tangentY 单位切线 y 分量。
 * @param normalX 单位法向 x 分量（切线逆时针 90°）。
 * @param normalY 单位法向 y 分量。
 * @param width 全宽笔宽（直径语义，半宽由绘制层自取）；恒 > 0。
 * @param pressureRatio 归一化档位回显：压感值或速度反向档位 ∈ [0,1]，供墨色 / 飞白分层。
 * @param arcRatio 累计弧长比例 ∈ [0,1]，供上层按位置做墨色渐变。
 */
data class StrokeProfilePoint(
    val x: Double,
    val y: Double,
    val tangentX: Double,
    val tangentY: Double,
    val normalX: Double,
    val normalY: Double,
    val width: Double,
    val pressureRatio: Double,
    val arcRatio: Double,
)

/**
 * 剖面上相邻两点构成的分段折线；下标回指 [InkStrokeProfile.points]，长度为抖动前几何长度。
 *
 * @param startIndex 起点下标。
 * @param endIndex 终点下标（恒为 startIndex + 1）。
 * @param length 段长（坐标单位）。
 */
data class StrokeProfileSegment(
    val startIndex: Int,
    val endIndex: Int,
    val length: Double,
)

/** 一笔推演完成后的只读剖面：逐点快照 + 分段折线 + 总弧长；上层拿不到内核可变状态。 */
data class InkStrokeProfile(
    val points: List<StrokeProfilePoint>,
    val segments: List<StrokeProfileSegment>,
    val totalLength: Double,
)

/**
 * 笔锋参数与阈值集中配置。阈值 / 系数全部钉在这一处，函数体内不散落魔法数；
 * 调参只动本类，不碰剖面推演逻辑。
 */
data class InkStrokeProfileConfig(
    /** 基准笔宽（直径语义）；必须 > 0，否则整笔拒入。 */
    val baseWidth: Double = DEFAULT_BASE_WIDTH,
    /** 采样点上限；超过则均匀抽稀，强制保留首尾端点。 */
    val maxSampleCount: Int = DEFAULT_MAX_SAMPLES,
    /** 起笔爬升段占总弧长比例 ∈ (0,1)；0 表示不起笔爬升。 */
    val onsetRatio: Double = DEFAULT_ONSET_RATIO,
    /** 收笔出锋段占总弧长比例 ∈ (0,1)；0 表示不做尾锋衰减。 */
    val releaseRatio: Double = DEFAULT_RELEASE_RATIO,
    /** 转折判定夹角阈值（弧度）；入 / 出切线夹角达到即记顿笔转折点。 */
    val cornerAngleRadians: Double = DEFAULT_CORNER_ANGLE,
    /** 顿笔加粗倍率；转折点宽度乘此值，邻位按半倍率过渡。 */
    val cornerBoost: Double = DEFAULT_CORNER_BOOST,
    /** 抖动振幅占基准笔宽比例；0 表示不抖。 */
    val jitterAmplitudeRatio: Double = DEFAULT_JITTER_RATIO,
    /** 尾锋残余宽度占基准笔宽比例；收笔最细处不低于此值，保证宽度恒正。 */
    val tipWidthRatio: Double = DEFAULT_TIP_RATIO,
    /** 速度模型系数：对齐规格 §7.4 `speed × 0.3`；越大速度收窄越敏感。 */
    val speedScale: Double = DEFAULT_SPEED_SCALE,
    /** 零长度段判定阈值：段长 ≤ 此值记重合段；总长度越限整笔拒入。 */
    val zeroLengthEps: Double = DEFAULT_ZERO_EPS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkStrokeProfileConfig = InkStrokeProfileConfig()

        const val DEFAULT_BASE_WIDTH: Double = 8.0
        const val DEFAULT_MAX_SAMPLES: Int = 256
        const val DEFAULT_ONSET_RATIO: Double = 0.12
        const val DEFAULT_RELEASE_RATIO: Double = 0.15
        /** 35°：小于此角视为平滑弯道，不触发顿笔加粗。 */
        const val DEFAULT_CORNER_ANGLE: Double = 0.6108652381980153
        const val DEFAULT_CORNER_BOOST: Double = 1.35
        const val DEFAULT_JITTER_RATIO: Double = 0.06
        const val DEFAULT_TIP_RATIO: Double = 0.04
        const val DEFAULT_SPEED_SCALE: Double = 0.3
        const val DEFAULT_ZERO_EPS: Double = 1e-9
    }
}

/**
 * 单名推演结果（sealed）：四种出口一一对应一条边界分支，禁 null、禁裸抛。
 */
sealed class InkStrokeProfileResult {

    /** 正常推演：采样数未超上限，附只读剖面。 */
    data class Sampled(val profile: InkStrokeProfile) : InkStrokeProfileResult()

    /** 采样过密已抽稀：附抽稀后剖面，reason 说明抽稀策略，原始 / 保留点数如实上报。 */
    data class Smoothed(
        val profile: InkStrokeProfile,
        val reason: SmoothReason,
        val originalCount: Int,
        val keptCount: Int,
    ) : InkStrokeProfileResult()

    /** 入口拒入：输入非法，未产出剖面；reason 说明拒入原因。 */
    data class Rejected(val reason: RejectionReason) : InkStrokeProfileResult()

    /** 数据不足：路径形态撑不起一笔几何（单点等），上层走待补数据分支。 */
    data class InsufficientData(val reason: InsufficientReason) : InkStrokeProfileResult()
}

/** 抽稀 / 平滑原因枚举；每条对应一条独立推演分支。 */
enum class SmoothReason {
    /** 采样数超上限，按弧长均匀抽稀并保留首尾端点。 */
    OVERSAMPLED_DECIMATED,
}

/** 拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class RejectionReason {
    /** 路径采样点为空。 */
    EMPTY_PATH,

    /** 坐标 / 压感 / 时间戳任一含 NaN 或 ±Infinity。 */
    NON_FINITE_INPUT,

    /** 基准笔宽为 0、负值或非有限。 */
    BASE_WIDTH_NON_POSITIVE,

    /** 相邻点全部重合，总长度为零，路径退化成点。 */
    ZERO_LENGTH_PATH,

    /** 采样上限配置 < 2，抽稀后无法成段。 */
    SAMPLE_LIMIT_INVALID,
}

/** 数据不足原因枚举；与拒入区分：输入合法但信息量不足以成笔。 */
enum class InsufficientReason {
    /** 单点路径：无对偶方向可算法向 / 切线 / 起收笔剖面。 */
    SINGLE_POINT,
}
