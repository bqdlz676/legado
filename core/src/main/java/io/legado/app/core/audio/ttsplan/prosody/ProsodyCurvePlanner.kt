package io.legado.app.core.audio.ttsplan.prosody

/**
 * 语速 / 音高曲线规划器（纯 JVM，零平台依赖）。
 *
 * 干什么：吃多段韵律参数请求，逐段解析——缺段落用前段继承（首段回基线）、越界钳制
 * 并留痕、相邻段出衔接记录（差值容差内判平滑）；另提供段间线性插值取样。
 *
 * 〔划界〕本件只算参数曲线，不接 TTS 引擎、不读时钟 / 网络 / 文件；时间由调用方按
 * nowMs 入参对齐，本件不持有系统钟。
 *
 * 〔边界口径〕空请求 → [ProsodyVerdict.EmptyInput]；参数非有限值 → [ProsodyVerdict.Rejected]；
 * 越界钳制写 notes；单段无衔接记录；同输入两次结果逐字段一致。
 */
object ProsodyCurvePlanner {

    /** 平滑容差：相邻段语速 / 音高差绝对值 ≤ 此值视为无跳变。 */
    const val SMOOTH_TOLERANCE: Float = 0.05f

    /** 规划结论封闭族：正常 / 输入为空 / 不可受理；各边界带原因，禁 null 兜底。 */
    sealed interface ProsodyVerdict {

        /** 正常出曲线：解析后各段、相邻衔接记录、钳制 / 继承备注。 */
        data class Normal(
            val segments: List<ResolvedSegment>,
            val transitions: List<ProsodyTransition>,
            val notes: List<String>,
        ) : ProsodyVerdict

        /** 输入为空：请求序列构不成曲线。 */
        data class EmptyInput(val reason: String) : ProsodyVerdict

        /** 不可受理：参数非有限值等，原样拒绝不兜底。 */
        data class Rejected(val reason: String) : ProsodyVerdict
    }

    /**
     * 规划多段韵律曲线。纯函数：校验顺序固定为空 → 非有限值 → 逐段解析，
     * 顺序写死是为了同输入两次走同一分支，保证确定性。
     */
    fun plan(requests: List<ProsodyRequest>): ProsodyVerdict {
        if (requests.isEmpty()) {
            return ProsodyVerdict.EmptyInput("韵律请求为空：构不成语速音高曲线")
        }
        requests.forEachIndexed { i, req ->
            req.speed?.let {
                if (!it.isFinite()) return ProsodyVerdict.Rejected("第 $i 段语速非有限值：$it")
            }
            req.pitch?.let {
                if (!it.isFinite()) return ProsodyVerdict.Rejected("第 $i 段音高非有限值：$it")
            }
        }

        val resolved = mutableListOf<ResolvedSegment>()
        val notes = mutableListOf<String>()
        var prevSpeed: Float? = null
        var prevPitch: Float? = null

        requests.forEachIndexed { i, req ->
            // 为什么：本段缺参数先沿前段继承；前段也缺（首段）由继承件回基线倍率。
            val rawSpeed = req.speed ?: ProsodyInheritance.inheritSpeed(prevSpeed)
            val rawPitch = req.pitch ?: ProsodyInheritance.inheritPitch(prevPitch)
            val speedClamped = ProsodyRange.clampSpeed(rawSpeed)
            val pitchClamped = ProsodyRange.clampPitch(rawPitch)
            if (speedClamped.clamped) {
                notes.add("第 $i 段语速 $rawSpeed 越界，已夹到 ${speedClamped.value}")
            }
            if (pitchClamped.clamped) {
                notes.add("第 $i 段音高 $rawPitch 越界，已夹到 ${pitchClamped.value}")
            }
            val seg = ResolvedSegment(
                index = i,
                label = req.label,
                speed = speedClamped.value,
                pitch = pitchClamped.value,
                inheritedSpeed = req.speed == null,
                inheritedPitch = req.pitch == null,
            )
            resolved.add(seg)
            prevSpeed = seg.speed
            prevPitch = seg.pitch
        }

        val transitions = mutableListOf<ProsodyTransition>()
        resolved.zipWithNext().forEach { (a, b) ->
            val speedDelta = abs(b.speed - a.speed)
            val pitchDelta = abs(b.pitch - a.pitch)
            transitions.add(
                ProsodyTransition(
                    fromIndex = a.index,
                    toIndex = b.index,
                    fromSpeed = a.speed,
                    toSpeed = b.speed,
                    fromPitch = a.pitch,
                    toPitch = b.pitch,
                    // 为什么：两轨差值都在容差内才判平滑；任一轨跳变即标记需做衔接斜坡。
                    smooth = speedDelta <= SMOOTH_TOLERANCE && pitchDelta <= SMOOTH_TOLERANCE,
                ),
            )
        }

        return ProsodyVerdict.Normal(resolved.toList(), transitions.toList(), notes.toList())
    }

    /** 段间线性插值：fraction 0..1，在衔接两端语速 / 音高之间取中间值；越界 fraction 钳制。 */
    fun interpolate(transition: ProsodyTransition, fraction: Float): ProsodyPoint {
        val p = fraction.coerceIn(0f, 1f)
        return ProsodyPoint(
            position = p,
            speed = transition.fromSpeed + (transition.toSpeed - transition.fromSpeed) * p,
            pitch = transition.fromPitch + (transition.toPitch - transition.fromPitch) * p,
        )
    }

    /** 绝对值辅助；只依赖 stdlib，不引 kotlin.math 之外的平台包。 */
    private fun abs(v: Float): Float = if (v < 0f) -v else v
}
