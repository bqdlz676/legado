package io.legado.app.ui.map.sandbox

/**
 * 地图标签「透明度随时间入/出、淡出结束再剔除」的时间驱动状态机。
 *
 * 纯 JVM：零协程、零定时器、零每帧集合分配；时钟由外部传入（[update] 的 nowMs），
 * 本类自己不起任何线程，也不读系统时钟，方便单测用固定时间序列逐帧驱动。
 *
 * 为什么不要 Map：标签数量有硬上限（[MAX_LABELS]），渲染层每帧要线性遍历，
 * Map 的哈希与字符串装箱在这条热路径上不划算；内部就是 id 数组 + 状态数组两条
 * 并行固定数组，按插入顺序存放，查找 / 遍历都是线性扫描。
 */
class SandboxLabelFader(
    private val fadeInMs: Long = 180L,
    private val fadeOutMs: Long = 220L,
) {

    private companion object {
        // 槽位硬上限：超限丢弃新 id，不扩容、不抛异常（线性遍历成本随槽位增长，必须封顶）。
        private const val MAX_LABELS = 512

        // 低于此透明度视为不可见：forEachActive 跳过，淡出到 0 后进入下一帧剔除流程。
        private const val ALPHA_EPS = 0.001f

        // 目标态常量：true = 可见（in），false = 不可见（out）。
        private const val TARGET_IN = true
        private const val TARGET_OUT = false
    }

    // 时长归一化：<=0 按 1ms 处理，防除零（时钟异常或配置误填都不能让除法炸掉）。
    private val fadeIn = if (fadeInMs <= 0L) 1L else fadeInMs
    private val fadeOut = if (fadeOutMs <= 0L) 1L else fadeOutMs

    // 两条并行固定数组：id 槽与状态槽一一对应；size 为已占用槽位数。
    private val ids = arrayOfNulls<String>(MAX_LABELS)
    private val states = Array(MAX_LABELS) { LabelState() }
    private var size = 0

    /**
     * 每帧推进一帧。
     *
     * @param nowMs 外部传入的单调时钟（ms）；允许同一帧重复调用，也允许倒退（异常时钟）。
     * @param visibleIds 本帧避让后在视野内的标签 id 列表；不在列表里的槽位转 out。
     *
     * 全程不新建集合、不拼接字符串；新 id 超过 [MAX_LABELS] 直接丢弃。
     */
    fun update(nowMs: Long, visibleIds: List<String>) {
        // 第一遍：命中可见 id —— 已存在则标记可见，不存在则开新槽；
        // 淡出中途复现回 in，锚定当前 alpha 作为起点，不跳回 0。
        for (k in visibleIds.indices) {
            val id = visibleIds[k]
            val idx = indexOf(id)
            if (idx >= 0) {
                val s = states[idx]
                s.seen = true
                if (s.target == TARGET_OUT) reappearToIn(nowMs, s)
            } else if (size < MAX_LABELS) {
                val i = size++
                ids[i] = id
                states[i].reset(nowMs)
                states[i].seen = true
            }
            // 槽位已满：新 id 丢弃，不扩容、不抛异常。
        }

        // 第二遍：未命中可见列表的槽位转 out；已在 out 状态的不重置 outStartMs，
        // 否则反复 update 会把淡出时间清零，淡出永远走不完。
        for (i in 0 until size) {
            val s = states[i]
            if (!s.seen && s.target == TARGET_IN) {
                s.target = TARGET_OUT
                s.outStartMs = nowMs
                s.outAnchorAlpha = s.lastAlpha
            }
            s.seen = false
        }

        // 第三遍：按 nowMs 推进各槽 alpha；淡出到 0 的槽位留一帧后剔除（下一帧 update 真正摘除），
        // 压缩时保持插入顺序，尾部槽位就地复用状态对象，不在帧上分配新对象。
        var write = 0
        for (i in 0 until size) {
            val s = states[i]
            val alpha = computeAlpha(nowMs, s)
            s.lastAlpha = alpha
            // 必须把上一帧时刻推进到本帧：computeAlpha 的倒退守卫比较的是 s.lastNow，
            // 不刷新它守卫就永远拿出生时刻做基准，时钟回退会被当成正常前进重算一遍（验收已抓）。
            s.lastNow = nowMs
            val gone = s.target == TARGET_OUT && alpha <= ALPHA_EPS
            if (gone) {
                if (s.dead) {
                    // 上一帧已记死，本帧摘除，不回写槽位。
                    continue
                }
                s.dead = true
            } else {
                s.dead = false
            }
            if (write != i) {
                ids[write] = ids[i]
                states[write] = s
            }
            write++
        }
        // 清空尾部被摘除槽位的 id 引用，避免字符串被槽位数组长期持有；状态对象就地复位复用。
        for (i in write until size) {
            ids[i] = null
            states[i].release()
        }
        size = write
    }

    /** 查询某标签当前缓存 alpha；不在机内返回 0。 */
    fun alphaOf(id: String): Float {
        val idx = indexOf(id)
        return if (idx >= 0) states[idx].lastAlpha else 0f
    }

    /** 线性遍历可见（alpha > eps）槽位；回调期间不分配集合。 */
    fun forEachActive(action: (id: String, alpha: Float) -> Unit) {
        for (i in 0 until size) {
            val s = states[i]
            if (s.lastAlpha > ALPHA_EPS) {
                action(ids[i]!!, s.lastAlpha)
            }
        }
    }

    /** 当前可见槽位数量（alpha > eps），与 forEachActive 实际访问条数一致。 */
    fun activeCount(): Int {
        var n = 0
        for (i in 0 until size) {
            if (states[i].lastAlpha > ALPHA_EPS) n++
        }
        return n
    }

    /** 清空所有槽位与计数，供场景重置 / 切书使用。 */
    fun clear() {
        for (i in 0 until size) {
            ids[i] = null
            states[i].release()
        }
        size = 0
    }

    // ───────────────────────────── 内部实现 ─────────────────────────────

    /** 线性查找 id 槽位；未命中返回 -1。 */
    private fun indexOf(id: String): Int {
        for (i in 0 until size) {
            if (ids[i] == id) return i
        }
        return -1
    }

    /** 淡出中途复现：回 in，锚定当前 alpha，从该值继续升到 1，不闪回 0。 */
    private fun reappearToIn(nowMs: Long, s: LabelState) {
        s.target = TARGET_IN
        s.inAnchorMs = nowMs
        s.inAnchorAlpha = s.lastAlpha
    }

    /**
     * alpha 纯函数：in 阶段从锚点 alpha 升到 1；out 阶段从锚点 alpha 降到 0。
     * 缓动统一走 [smoothstep]；结果夹到 0..1 闭区间。
     */
    private fun computeAlpha(nowMs: Long, s: LabelState): Float {
        // 时钟倒退：不推进、保持当前 alpha，不产生负时间。
        if (nowMs < s.lastNow) return s.lastAlpha
        val alpha = if (s.target == TARGET_IN) {
            val t = ((nowMs - s.inAnchorMs).toDouble() / fadeIn).coerceIn(0.0, 1.0)
            s.inAnchorAlpha + (1.0 - s.inAnchorAlpha) * smoothstep(t)
        } else {
            val t = ((nowMs - s.outStartMs).toDouble() / fadeOut).coerceIn(0.0, 1.0)
            s.outAnchorAlpha * (1.0 - smoothstep(t))
        }
        return alpha.coerceIn(0.0, 1.0).toFloat()
    }

    /** smoothstep：t*t*(3-2t)。非线性缓动，避免线性淡入淡出在深色绢帛底上看出「硬起硬落」。 */
    private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

    /**
     * 单槽可变状态：id 由外部数组持有，这里只存时间锚点、缓存 alpha 与临时标记。
     * 字段全部可变，槽位复用时走 [reset] / [release]，不在帧上新建状态对象。
     */
    private class LabelState {
        var target: Boolean = TARGET_OUT
        var seen: Boolean = false
        var dead: Boolean = false
        var inAnchorMs: Long = 0L
        var inAnchorAlpha: Float = 0f
        var outStartMs: Long = 0L
        var outAnchorAlpha: Float = 0f
        var lastNow: Long = 0L
        var lastAlpha: Float = 0f

        /** 新槽位入机：目标 in，锚定在 nowMs、alpha 0 起淡入。 */
        fun reset(nowMs: Long) {
            target = TARGET_IN
            seen = false
            dead = false
            inAnchorMs = nowMs
            inAnchorAlpha = 0f
            outStartMs = 0L
            outAnchorAlpha = 0f
            lastNow = nowMs
            lastAlpha = 0f
        }

        /** 槽位摘除 / 清空：复位全部字段，留给后续槽位复用。 */
        fun release() {
            target = TARGET_OUT
            seen = false
            dead = false
            inAnchorMs = 0L
            inAnchorAlpha = 0f
            outStartMs = 0L
            outAnchorAlpha = 0f
            lastNow = 0L
            lastAlpha = 0f
        }
    }
}
