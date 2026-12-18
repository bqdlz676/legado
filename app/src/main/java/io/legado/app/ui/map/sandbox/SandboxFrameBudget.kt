package io.legado.app.ui.map.sandbox

/**
 * 沙盘质量档位：只出「该用哪一档网格 + 该关哪一层」的决策，不碰渲染代码。
 *
 * 降级顺序按「最不影响信息」到「最影响信息」排列：先关雾气氛围 → 再压粒子密度 →
 * 再降网格密度 → 最后压标注密度；回稳时按逆序逐级回升。
 *
 * @param level 档位序号，0 = 全量，越大越省；与 [SandboxQualityTier] 枚举下标一一对应。
 * @param meshSteps 该档地形网格边点数，取自 [SandboxConfig] 三档常数。
 */
enum class SandboxQualityTier(val level: Int, val meshSteps: Int) {
    // 全量：高网格 + 雾 + 全粒子 + 全标注。
    FULL(0, SandboxConfig.TERRAIN_MESH_STEPS_HIGH),

    // 第一档降级：关掉雾气氛围层（氛围层最不承载地形与地理信息，先削）。
    LIGHT_FOG(1, SandboxConfig.TERRAIN_MESH_STEPS_HIGH),

    // 第二档降级：削减粒子密度（光柱 / 尘埃等氛围粒子，仍不动地形与标注）。
    LIGHT_PARTICLE(2, SandboxConfig.TERRAIN_MESH_STEPS_HIGH),

    // 第三档降级：网格降一档（地形隆起与光照保留，只降三角面密度）。
    LIGHT_MESH(3, SandboxConfig.TERRAIN_MESH_STEPS_MID),

    // 第四档降级：网格最低档 + 压标注密度（标注最影响信息，最后才动）。
    LIGHT_LABEL(4, SandboxConfig.TERRAIN_MESH_STEPS_LOW),
}

/**
 * 帧预算守护：收最近若干帧的耗时，算 p50/p90，输出当前质量档位。
 *
 * 纯 JVM、无 Android 依赖，帧循环侧每帧调 [record] 喂入单帧毫秒数，读取 [tier] 与
 * 各 `*Reduced` / [fogEnabled] 开关决定本帧怎么画；本类不触发任何重绘。
 *
 * 升降级都是逐级、带连续帧计数与滞回阈值，避免一帧尖峰或阈值附近抖动造成档位横跳。
 */
class SandboxFrameBudget(
    private val windowFrames: Int = 30,
    private val targetFps: Int = 55,
    private val heavyFramesToDowngrade: Int = 8,
    private val calmFramesToUpgrade: Int = 120,
) {
    // 定长环形缓冲：数组预分配，record 只覆写最旧帧，运行期不 new 集合、零额外分配。
    private val ring = LongArray(windowFrames.coerceAtLeast(1))
    private var head = 0
    private var _sampleCount = 0

    // 分位临时数组复用：拷贝与排序只在 p50/p90 getter 内发生，scratch 跨调用复用。
    private val scratch = LongArray(ring.size)

    private var currentTier = SandboxQualityTier.FULL

    // 连续超重 / 连续回稳帧计数；任一计数达标才触发一次档位变化，随后清零重来。
    private var heavyStreak = 0
    private var calmStreak = 0

    // 单帧预算阈值：超过即超重；0.8 倍为回稳阈值，两者之间的灰区不触发任何升降（双重滞回防抖）。
    private val heavyThreshold = 1000.0 / targetFps.coerceAtLeast(1)
    private val calmThreshold = heavyThreshold * 0.8

    /** 喂入一帧耗时（毫秒）。无效样本（<=0）直接丢弃，不计入窗口也不打断连续计数。 */
    fun record(frameMs: Long) {
        // frameMs<=0 视为无效样本：直接丢弃，既不进环形缓冲，也不重置 heavy/calm 连续计数。
        if (frameMs <= 0) return

        ring[head] = frameMs
        head = (head + 1) % ring.size
        if (_sampleCount < ring.size) _sampleCount++

        when {
            // 超重分支：连续超重够数才降一档；单帧尖峰由 heavyStreak 累计门槛挡住。
            frameMs > heavyThreshold -> {
                heavyStreak++
                calmStreak = 0
                if (heavyStreak >= heavyFramesToDowngrade &&
                    currentTier.level < SandboxQualityTier.entries.last().level
                ) {
                    currentTier = SandboxQualityTier.entries[currentTier.level + 1]
                    // 降档后计数器清零重来：下一轮超重仍需连续够数才再降，不连跳。
                    heavyStreak = 0
                    calmStreak = 0
                }
            }

            // 回稳分支：连续回稳够数才升一档；最高回 FULL。
            frameMs <= calmThreshold -> {
                heavyStreak = 0
                calmStreak++
                if (calmStreak >= calmFramesToUpgrade && currentTier.level > 0) {
                    currentTier = SandboxQualityTier.entries[currentTier.level - 1]
                    // 升档后同样清零：继续回稳够数才再升一档，避免一步跳回全量。
                    heavyStreak = 0
                    calmStreak = 0
                }
            }

            // 灰区帧：耗时介于回稳阈值与超重阈值之间，两条连续计数都清零，
            // 防止在阈值附近来回抖动时档位反复横跳。
            else -> {
                heavyStreak = 0
                calmStreak = 0
            }
        }
    }

    /** 窗口内样本数（<= windowFrames）；无效样本不计入。 */
    val sampleCount: Int get() = _sampleCount

    /** 当前质量档位；决策只读，外部不可直接改档。 */
    val tier: SandboxQualityTier get() = currentTier

    /** p50 帧耗时（毫秒）；无样本时返回 0。 */
    val p50Ms: Float get() = percentile(0.5)

    /** p90 帧耗时（毫秒）；无样本时返回 0。 */
    val p90Ms: Float get() = percentile(0.9)

    /** 雾气层是否开启：仅全量档保留雾。 */
    fun fogEnabled(): Boolean = currentTier.level <= 0

    /** 粒子是否已削减：第二档降级起削减粒子。 */
    fun particlesReduced(): Boolean = currentTier.level >= 2

    /** 网格是否已降档：第三档降级起降网格。 */
    fun meshReduced(): Boolean = currentTier.level >= 3

    /** 标注是否已压密度：最低档才压标注。 */
    fun labelsReduced(): Boolean = currentTier.level >= 4

    /** 清空窗口与计数器、档位回 FULL；切场景 / 尺寸变化时调用。 */
    fun reset() {
        ring.fill(0)
        head = 0
        _sampleCount = 0
        heavyStreak = 0
        calmStreak = 0
        currentTier = SandboxQualityTier.FULL
    }

    /**
     * 取窗口样本的指定分位（线性插值，0..1）。
     * 拷贝只在本 getter 内发生：先复制到预分配的 scratch 再排序，scratch 复用不新建数组。
     */
    private fun percentile(q: Double): Float {
        // 样本不足（无样本）返回 0。
        if (_sampleCount == 0) return 0f
        System.arraycopy(ring, 0, scratch, 0, _sampleCount)
        scratch.sort(0, _sampleCount)
        val n = _sampleCount
        val rank = (n - 1) * q
        val lo = rank.toInt()
        val hi = minOf(lo + 1, n - 1)
        val frac = rank - lo
        return (scratch[lo] + (scratch[hi] - scratch[lo]) * frac).toFloat()
    }
}
