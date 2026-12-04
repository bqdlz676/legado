package io.legado.app.core.sky

/**
 * 星空天象层 · 流星事件生成与帧内调度内核（纯 JVM、纯函数、确定性，零平台依赖）。
 * 归属：给定种子、累计时钟毫秒、上一帧残留流星、帧间隔、屏幕逻辑宽高、低端机开关、
 * 帧预算连续超限标记、缩放档，算出本帧新增流星（起点 / 终点归一化坐标、已飞行进度、
 * 拖尾长度、亮度档、头部色名、剩余寿命）、本帧仍需绘制列表、逐条丢弃原因与总条数。
 * 只出描述，不绘制、不读系统时钟（时间由入参给）、不取平台随机。
 *
 * 规格回源（切片-26，`docs/落文-规格切片/切片-26-星空天象层.md`）：流星头部 `#FFFDF6`
 * （:100，规格:195），头部色名只取 P1 口径「纸白 / 暖白」，本件不写 hex；低端机关闭流星
 * （:119，规格:212，八态第 5 条）；低帧率降级先关流星（:142，规格:300，§六第 4 条）；
 * 空态兜底种子 9173（:120，规格:213）；间隔区间 90_000 / 240_000ms（:71，规格:355）。
 * 兜底项（规格未给数值，理由见报告参数表）：并发上限、寿命区间、拖尾长度、亮度档分布、帧间隔钳位。
 * 边界口径：屏幕宽高 ≤0 → [MeteorShowerVerdict.InvalidViewport]；帧间隔 ≤0 或 >1s 钳位留痕；
 * 缩放档越界钳回 [0,2]；种子 0 / 负数 / 超大值归一化出序列；非法输入不穿透异常，全走 sealed 或留痕。
 */
object MeteorShowerPlanner {

    /** 流星间隔随机区间下界（毫秒）：切片-26:71，规格:355。 */
    const val METEOR_INTERVAL_MIN_MS: Long = 90_000L

    /** 流星间隔随机区间上界（毫秒）：切片-26:71，规格:355。 */
    const val METEOR_INTERVAL_MAX_MS: Long = 240_000L

    /**
     * 兜底空态种子：切片-26:120，规格:213；PRNG 归一化后状态为 0 时回填此值，保证序列非空。
     */
    const val FALLBACK_SEED: Long = 9173L

    /**
     * 同屏并发上限（条）：兜底。规格未给同屏流星条数；流星属罕见偶发事件，肉眼同屏可见
     * 2–4 条，取 4 封条——上限封满即不再生成，而不是按比例减量。
     */
    const val MAX_CONCURRENT: Int = 4

    /** 单条寿命区间下界（毫秒）：兜底。参照星空过渡 `SKY_TRANSITION_MS=600L`（切片-26:63，规格:347）量级。 */
    const val LIFE_MIN_MS: Long = 700L

    /** 单条寿命区间上界（毫秒）：兜底；肉眼划过可见约 1–2 秒，不超过 1.3s。 */
    const val LIFE_MAX_MS: Long = 1_300L

    /** 拖尾长度下界（占屏幕高度归一化比例）：兜底；规格未给拖尾长度。 */
    const val TRAIL_MIN_01: Double = 0.06

    /** 拖尾长度上界（占屏幕高度归一化比例）：兜底。 */
    const val TRAIL_MAX_01: Double = 0.14

    /** 帧间隔钳位上限（毫秒）：兜底；>1s 的极端间隔按 1s 推进寿命与概率，避免一帧burst出一串。 */
    const val MAX_FRAME_DELTA_MS: Long = 1_000L

    /** 合法缩放档下界。 */
    const val ZOOM_TIER_MIN: Int = 0

    /** 合法缩放档上界。 */
    const val ZOOM_TIER_MAX: Int = 2

    /** 头部色名固定口径之一：纸白（对应规格:195 流星头部 `#FFFDF6`，本件不写 hex）。 */
    const val HEAD_COLOR_PAPER_WHITE: String = "纸白"

    /** 头部色名固定口径之一：暖白（暗档头部向暖端，切片-26:97「纸白→暖白」映射口径）。 */
    const val HEAD_COLOR_WARM_WHITE: String = "暖白"

    /**
     * 派生每分钟期望条数：由规格:355 区间均值反推。均值间隔 = (90_000+240_000)/2 = 165_000ms，
     * 每分钟条数 = 60_000 / 均值间隔。规格只给随机区间，此比率为派生口径，报告参数表标注。
     */
    val METEORS_PER_MINUTE: Double =
        60_000.0 / ((METEOR_INTERVAL_MIN_MS + METEOR_INTERVAL_MAX_MS) / 2.0)

    /**
     * 亮度档：从亮到暗三档；`rank` 越小越亮。头部色名随档位走：亮 / 常亮用纸白，暗档用暖白。
     */
    enum class BrightnessTier(val rank: Int) {
        /** 亮档：头部纸白。 */
        BRIGHT(0),

        /** 常亮档：头部纸白。 */
        NORMAL(1),

        /** 暗档：头部暖白。 */
        FAINT(2),
        ;

        /** 本档头部色名（P1 口径，禁 hex）。 */
        val headColorName: String
            get() = if (this == FAINT) HEAD_COLOR_WARM_WHITE else HEAD_COLOR_PAPER_WHITE
    }

    /**
     * 丢弃 / 拦截原因码：四态互斥，逐条留痕；低端机与预算超限在生成闸口封 0 条，
     * 并发上限封超出部分，寿命尽由残留推进结算。
     */
    enum class DropReason {
        /** 低端机：流星层关闭（切片-26:119，规格:212）。 */
        LOW_END,

        /** 帧预算连续超限：本帧不生成（切片-26:142，规格:300 降级顺序首条）。 */
        BUDGET_OVER,

        /** 同屏并发上限封条：超出 [MAX_CONCURRENT] 的候选不再入列。 */
        CONCURRENCY_CAP,

        /** 寿命尽：剩余寿命推进到 ≤0，本帧起不再绘制。 */
        LIFETIME_ENDED,
    }

    /** 生成闸口状态：开放 / 低端机关闭 / 预算超限关闭。并发封条按候选逐条记账，不进闸口态。 */
    enum class SpawnGate {
        /** 闸口开放，按频次概率滚动是否生成。 */
        OPEN,

        /** 低端机关闭流星。 */
        LOW_END,

        /** 帧预算连续超限，本帧不生成。 */
        BUDGET_OVER,
    }

    /**
     * 待调度流星快照；字段只读，本件绝不就地修改入参集合。
     *
     * @param id 稳定标识：由种子 + 累计时钟 + 帧内序号确定性派生，同输入两次逐序一致
     * @param startX 起点归一化横坐标 [0,1]
     * @param startY 起点归一化纵坐标 [0,1]（上部天区）
     * @param endX 终点归一化横坐标 [0,1]
     * @param endY 终点归一化纵坐标 [0,1]
     * @param progress 已飞行进度 [0,1]：1 − 剩余寿命 / 总寿命
     * @param trailLength01 拖尾长度（占屏幕高度归一化比例）
     * @param brightness 亮度档
     * @param headColorName 头部色名，仅 [HEAD_COLOR_PAPER_WHITE] / [HEAD_COLOR_WARM_WHITE]
     * @param remainingLifeMs 剩余寿命毫秒；≤0 即寿命尽，不入绘制列表
     * @param totalLifeMs 总寿命毫秒
     */
    data class Meteor(
        val id: String,
        val startX: Double,
        val startY: Double,
        val endX: Double,
        val endY: Double,
        val progress: Double,
        val trailLength01: Double,
        val brightness: BrightnessTier,
        val headColorName: String,
        val remainingLifeMs: Long,
        val totalLifeMs: Long,
    )

    /**
     * 帧上下文入参快照；入参集合在件内复制后操作，调用方原集合不被改写。
     *
     * @param seed 随机种子：整数；0 / 负数 / 超大值均归一化，不抛异常
     * @param clockMs 累计时钟毫秒（入参给，本件不读系统时钟）
     * @param previous 上一帧仍需绘制的流星列表
     * @param frameDeltaMs 当前帧间隔毫秒；≤0 不推进，> [MAX_FRAME_DELTA_MS] 钳位
     * @param widthPx 屏幕逻辑宽；≤0 落 [MeteorShowerVerdict.InvalidViewport]
     * @param heightPx 屏幕逻辑高；≤0 落 [MeteorShowerVerdict.InvalidViewport]
     * @param lowEnd 低端机开关：true 时流星层关闭，残留全部留痕清出
     * @param budgetOver 帧预算是否已连续超限：true 时本帧不生成新流星
     * @param zoomTier 缩放档；越界钳回 [ZOOM_TIER_MIN, ZOOM_TIER_MAX] 并留痕
     */
    data class MeteorFrameInput(
        val seed: Long,
        val clockMs: Long,
        val previous: List<Meteor>,
        val frameDeltaMs: Long,
        val widthPx: Int,
        val heightPx: Int,
        val lowEnd: Boolean,
        val budgetOver: Boolean,
        val zoomTier: Int,
    )

    /** 被丢弃 / 被拦截流星留痕：原因码 + 原值回显，供上层降级回显与计数核对。 */
    data class DroppedMeteor(
        val id: String,
        val reason: DropReason,
        val reasonLabel: String,
        val remainingLifeMs: Long,
        val note: String,
    )

    /** 调度结论封闭状态：正常调度 / 视口非法。两态互斥，禁 `null`、禁静默降级。 */
    sealed interface MeteorShowerVerdict {

        /**
         * 正常调度结论：本帧新增 + 本帧可见 + 逐条丢弃留痕 + 原因计数 + 可见总条数。
         *
         * @param spawned 本帧新增流星，按生成序排列
         * @param visible 本帧仍需绘制列表：残留存活者在前，本帧新增在后，确定性有序
         * @param dropped 被丢弃 / 被拦截清单，逐条带原因
         * @param droppedByReason 各原因计数；未出现的原因不在表内
         * @param totalCount 可见列表条数（= visible.size）
         * @param gate 生成闸口状态
         * @param zoomCoerced true 缩放档越界，已钳回合法区间
         * @param deltaClamped true 帧间隔 > [MAX_FRAME_DELTA_MS]，已钳位推进
         * @param note 人读结论一句
         */
        data class Planned(
            val spawned: List<Meteor>,
            val visible: List<Meteor>,
            val dropped: List<DroppedMeteor>,
            val droppedByReason: Map<DropReason, Int>,
            val totalCount: Int,
            val gate: SpawnGate,
            val zoomCoerced: Boolean,
            val deltaClamped: Boolean,
            val note: String,
        ) : MeteorShowerVerdict

        /** 视口非法：屏幕宽或高 ≤0；本态不做寿命推进与生成判断。 */
        data class InvalidViewport(
            val widthPx: Int,
            val heightPx: Int,
            val reason: String,
        ) : MeteorShowerVerdict
    }

    /**
     * 调度一帧流星：纯函数、确定性；同种子 + 同帧序列两次返回逐帧逐字段一致。
     * 校验顺序：视口 → 帧间隔钳位 → 缩放档钳位 → 闸口判定（低端机 / 预算超限）→
     * 残留寿命推进 → 频次概率滚动 → 并发封条 → 新增流星落档。
     */
    fun planFrame(input: MeteorFrameInput): MeteorShowerVerdict {
        // ① 视口非法：宽或高 ≤0 没有可见区域，归一化坐标也无从贴合。
        if (input.widthPx <= 0 || input.heightPx <= 0) {
            return MeteorShowerVerdict.InvalidViewport(
                widthPx = input.widthPx,
                heightPx = input.heightPx,
                reason = "屏幕逻辑宽高必须为正，实得 ${input.widthPx}×${input.heightPx}",
            )
        }

        // ② 帧间隔钳位：≤0 不推进；>1s 按 1s 推进，避免极端间隔一帧 burst 一串。
        val rawDelta = input.frameDeltaMs
        val deltaClamped = rawDelta > MAX_FRAME_DELTA_MS
        val deltaMs = when {
            rawDelta <= 0L -> 0L
            deltaClamped -> MAX_FRAME_DELTA_MS
            else -> rawDelta
        }

        // ③ 缩放档钳位：越界有限值钳回 [0,2]，留痕交上层。
        val zoomCoerced = input.zoomTier !in ZOOM_TIER_MIN..ZOOM_TIER_MAX
        val zoomTier = input.zoomTier.coerceIn(ZOOM_TIER_MIN, ZOOM_TIER_MAX)
        val zoom01 = (zoomTier - ZOOM_TIER_MIN).toDouble() / (ZOOM_TIER_MAX - ZOOM_TIER_MIN)

        // ④ 闸口判定：低端机最优先（切片-26:119）；其次预算超限（切片-26:142 降级首条）。
        val gate = when {
            input.lowEnd -> SpawnGate.LOW_END
            input.budgetOver -> SpawnGate.BUDGET_OVER
            else -> SpawnGate.OPEN
        }

        val dropped = mutableListOf<DroppedMeteor>()
        val retained = mutableListOf<Meteor>()

        // ⑤ 残留寿命推进：低端机清出全部残留；其余逐条扣寿命，≤0 记 LIFETIME_ENDED。
        for (meteor in input.previous.map { it.copy() }) {
            if (gate == SpawnGate.LOW_END) {
                dropped += DroppedMeteor(
                    id = meteor.id,
                    reason = DropReason.LOW_END,
                    reasonLabel = "低端机关闭流星层",
                    remainingLifeMs = meteor.remainingLifeMs,
                    note = "切片-26:119 八态第 5 条：银河 / 尘粒 / 流星关闭",
                )
                continue
            }
            val remaining = meteor.remainingLifeMs - deltaMs
            if (remaining <= 0L) {
                dropped += DroppedMeteor(
                    id = meteor.id,
                    reason = DropReason.LIFETIME_ENDED,
                    reasonLabel = "寿命尽",
                    remainingLifeMs = meteor.remainingLifeMs,
                    note = "剩余寿命推进到 ≤0，本帧起不再绘制",
                )
            } else {
                retained += meteor.copy(
                    remainingLifeMs = remaining,
                    progress = progressOf(remaining, meteor.totalLifeMs),
                )
            }
        }

        // ⑥ 闸口关闭：不滚动频次、不生成；残留按上一步结论可见 / 清出。
        if (gate != SpawnGate.OPEN) {
            return finish(
                input = input,
                retained = retained,
                spawned = emptyList(),
                dropped = dropped,
                gate = gate,
                zoomCoerced = zoomCoerced,
                deltaClamped = deltaClamped,
                zoom01 = zoom01,
            )
        }

        // ⑦ 频次概率：每分钟期望条数 × 本帧占比；概率钳 [0,1]，一帧至多生成一条。
        val probability = (METEORS_PER_MINUTE * deltaMs / 60_000.0).coerceIn(0.0, 1.0)
        val rng = DeterministicRng(input.seed, input.clockMs)
        val willSpawn = deltaMs > 0L && rng.nextUnit() < probability

        val spawned = mutableListOf<Meteor>()
        if (willSpawn) {
            // ⑧ 并发封条：已存活 + 待生成达到上限，超出候选记 CONCURRENCY_CAP，不减量保数。
            if (retained.size + spawned.size >= MAX_CONCURRENT) {
                dropped += DroppedMeteor(
                    id = "m-${input.seed}-${input.clockMs}-cap",
                    reason = DropReason.CONCURRENCY_CAP,
                    reasonLabel = "同屏并发上限封条",
                    remainingLifeMs = 0L,
                    note = "存活 ${retained.size} 条已达上限 $MAX_CONCURRENT，本候选不入列",
                )
            } else {
                spawned += spawnMeteor(rng, input, retained.size + spawned.size, zoom01)
            }
        }

        return finish(
            input = input,
            retained = retained,
            spawned = spawned,
            dropped = dropped,
            gate = gate,
            zoomCoerced = zoomCoerced,
            deltaClamped = deltaClamped,
            zoom01 = zoom01,
        )
    }

    /** 汇总结论：可见 = 存活残留 + 本帧新增；原因计数按丢弃清单聚合；总条数 = 可见条数。 */
    private fun finish(
        input: MeteorFrameInput,
        retained: List<Meteor>,
        spawned: List<Meteor>,
        dropped: List<DroppedMeteor>,
        gate: SpawnGate,
        zoomCoerced: Boolean,
        deltaClamped: Boolean,
        zoom01: Double,
    ): MeteorShowerVerdict {
        val visible = retained + spawned
        val droppedByReason = dropped.groupingBy { it.reason }.eachCount()
        val note = when {
            gate == SpawnGate.LOW_END -> "低端机：流星层关闭，本帧 0 新增、残留全清留痕"
            gate == SpawnGate.BUDGET_OVER -> "帧预算连续超限：本帧不生成新流星，存活残留继续收束"
            spawned.isEmpty() && retained.isEmpty() -> "本帧无可见流星"
            spawned.isEmpty() -> "频次概率未命中，本帧无新增，残留继续推进"
            else -> "本帧新增 ${spawned.size} 条，可见共 ${visible.size} 条（缩放档 $zoom01）"
        }
        return MeteorShowerVerdict.Planned(
            spawned = spawned.toList(),
            visible = visible.toList(),
            dropped = dropped.toList(),
            droppedByReason = droppedByReason,
            totalCount = visible.size,
            gate = gate,
            zoomCoerced = zoomCoerced,
            deltaClamped = deltaClamped,
            note = note,
        )
    }

    /** 生成一条新流星：坐标上部天区起、斜向下落；参数全部取自确定性 PRNG，禁平台随机。 */
    private fun spawnMeteor(
        rng: DeterministicRng,
        input: MeteorFrameInput,
        index: Int,
        zoom01: Double,
    ): Meteor {
        val totalLife = rng.nextRange(LIFE_MIN_MS.toDouble(), LIFE_MAX_MS.toDouble()).toLong()
        val startX = rng.nextRange(0.15, 0.85)
        val startY = rng.nextRange(0.05, 0.35)
        val drift = rng.nextRange(0.15, 0.45)
        val dir = if (rng.nextUnit() < 0.5) -1.0 else 1.0
        val endX = (startX + dir * drift).coerceIn(0.0, 1.0)
        val endY = (startY + rng.nextRange(0.30, 0.50)).coerceIn(0.0, 0.95)
        val brightness = when (val u = rng.nextUnit()) {
            in 0.0..0.25 -> BrightnessTier.BRIGHT
            in 0.25..0.70 -> BrightnessTier.NORMAL
            else -> BrightnessTier.FAINT
        }
        val trailFactor = 0.9 + 0.1 * zoom01
        val trailLength01 = (rng.nextRange(TRAIL_MIN_01, TRAIL_MAX_01) * trailFactor).coerceIn(
            TRAIL_MIN_01,
            TRAIL_MAX_01,
        )
        return Meteor(
            id = "m-${input.seed}-${input.clockMs}-$index",
            startX = startX,
            startY = startY,
            endX = endX,
            endY = endY,
            progress = 0.0,
            trailLength01 = trailLength01,
            brightness = brightness,
            headColorName = brightness.headColorName,
            remainingLifeMs = totalLife,
            totalLifeMs = totalLife,
        )
    }

    /** 已飞行进度：1 − 剩余 / 总寿命；总寿命 ≤0 兜底为 0，结果钳 [0,1]。 */
    private fun progressOf(remaining: Long, totalLife: Long): Double {
        if (totalLife <= 0L) return 0.0
        val ratio = 1.0 - remaining.toDouble() / totalLife.toDouble()
        return ratio.coerceIn(0.0, 1.0)
    }

    /**
     * 确定性 PRNG：线性同余（LCG）自实现，状态由入参种子 + 累计时钟派生。
     * 为什么不用 `java.util.Random` / `kotlin.random.Random`：其内部实现版本随 JDK / 库
     * 演进，跨环境序列不保证逐位一致；本件要求同种子同帧序列逐帧复现，故固定 LCG 常数自走一格。
     * 常数口径同 `core/port/FakeRandomPort`（Numerical Recipes 乘法 / 增量），只要求确定性，
     * 不要求密码学强度。
     */
    private class DeterministicRng(seed: Long, clockMs: Long) {

        // 0x9E3779B97F4A7C15 按有符号 Long 补码书写；位模式不变。
        private var state: Long = normalize(seed xor clockMs xor -7046029254386353131L)

        /** 状态归一化：0 值回填 [FALLBACK_SEED]（切片-26:120）；负数 / 超大值按位异或折入。 */
        private fun normalize(v: Long): Long {
            var value = v
            if (value == 0L) value = FALLBACK_SEED
            return value
        }

        /** 推进一格 LCG；64 位溢出按 Long 回绕，确定性跨 JVM 一致。 */
        private fun advance() {
            state = state * 6364136223846793005L + 1442695040888963407L
        }

        /** 返回 [0,1) 单位均匀值；取高位 53 位除 2^53，避开 double 精度边界。 */
        fun nextUnit(): Double {
            advance()
            return (state ushr 11).toDouble() / 9007199254740992.0
        }

        /** 返回 [min,max) 区间均匀值；min ≥ max 时回退 min（非法区间不抛）。 */
        fun nextRange(min: Double, max: Double): Double {
            if (max <= min) return min
            return min + (max - min) * nextUnit()
        }
    }
}
