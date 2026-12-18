package io.legado.app.ui.map.sandbox

/**
 * 沙盘 · 逍遥态（庄子思想融入，2026-12-18）。
 *
 * 三条研究结论落成可计算的做法：
 * 1. 有待账：[Dependence] 把《逍遥游》「谁还在待」的论证骨架变成可清点的账——
 *    有待于己（还选着棋子）、有待于物（chrome 读数还挂着）、有待于言（信息卡还在说话）。
 *    清单清空即「无待」，与至人无己、神人无功、圣人无名一一对应。
 * 2. 心斋三境：[ZhaiPhase] 把《人间世》「唯道集虚。虚者，心斋也」与《大宗师》「坐忘」「物化」
 *    变成静置时间轴：醒 →（8s 无触摸）虚（chrome 隐去）→（24s）忘 →（48s 且无己）化（镜头自漂）。
 * 3. 有己则不能化：[phaseFor] 里还选着棋子（有待于己）时链条停在「忘」，不进物化——
 *    「若夫乘天地之正……彼且恶乎待哉」：还有一物拽在手里，就游不起来。
 *
 * 为什么阈值是 8s / 24s / 48s：虚是「放手」的门槛，要短到用户抬眼就能撞见；忘要长到不是
 * 惩罚；化放在 48s——用户已经不是在「看地图」，而是忘了自己在看。三个门槛都是常数，改它
 * 必须同步改单测，防止手感被悄悄改掉。
 *
 * 纯 JVM、可注入时钟：单测喂固定毫秒断言，不依赖 Android / Compose。
 */
enum class Dependence(val label: String, val release: String) {
    /** 有待于己：还选着一枚棋子，视角与操作被「我的选择」绑住。 */
    JI("有待于己", "无己：点空地松开棋子"),

    /** 有待于物：顶栏、时间轴、回合读数还挂在画面上。 */
    WU("有待于物", "无功：静置入「虚」，chrome 自隐"),

    /** 有待于言：悬浮信息卡还在说话。 */
    YAN("有待于言", "无名：等信息卡自行过期"),
}

/** 心斋三境：醒（AWAKE）→ 虚（XU）→ 忘（WANG）→ 化（HUA）。 */
enum class ZhaiPhase(val label: String) {
    /** 醒：正常交互态。 */
    AWAKE("醒"),

    /** 虚：8s 无触摸，chrome 隐去（心斋——唯道集虚）。 */
    XU("虚"),

    /** 忘：24s 无触摸，连读数也不在，天地自现（坐忘——离形去知）。 */
    WANG("忘"),

    /** 化：48s 无触摸且无待，镜头极慢自漂（物化——不知周之梦为胡蝶与）。 */
    HUA("化"),
}

/**
 * 逍遥态状态机（纯 JVM）。
 *
 * 用法：壳层在任一触摸时 [touch]；帧时钟（或计时器）推进时调 [update] 取当前境。
 */
class XiaoyaoState(private val clock: () -> Long = { System.currentTimeMillis() }) {

    var phase: ZhaiPhase = ZhaiPhase.AWAKE
        private set

    private var lastTouchMs: Long = clock()

    /** 任一触摸：心斋归零，回到「醒」。 */
    fun touch(nowMs: Long = clock()) {
        lastTouchMs = nowMs
        phase = ZhaiPhase.AWAKE
    }

    /**
     * 推进到 [nowMs]：按静置时长落境（有己则不能化，见 companion [phaseFor]）。
     *
     * @param hasSelection 是否还选着棋子（有待于己）；为 true 时最高只到「忘」。
     */
    fun update(nowMs: Long = clock(), hasSelection: Boolean = false): ZhaiPhase {
        phase = phaseFor(nowMs - lastTouchMs, hasSelection)
        return phase
    }

    companion object {

        /** 入「虚」门槛：8s 无触摸。 */
        const val XU_AFTER_MS: Long = 8_000L

        /** 入「忘」门槛：24s 无触摸。 */
        const val WANG_AFTER_MS: Long = 24_000L

        /** 入「化」门槛：48s 无触摸且无待。 */
        const val HUA_AFTER_MS: Long = 48_000L

        /**
         * 按静置时长判境。
         *
         * @param idleMs 距最后一次触摸的毫秒数
         * @param hasSelection 是否还选着棋子（有待于己）
         * @return 当前应处的境；有己时最高只到「忘」，不入「化」。
         */
        fun phaseFor(idleMs: Long, hasSelection: Boolean = false): ZhaiPhase = when {
            idleMs < XU_AFTER_MS -> ZhaiPhase.AWAKE
            idleMs < WANG_AFTER_MS -> ZhaiPhase.XU
            idleMs < HUA_AFTER_MS || hasSelection -> ZhaiPhase.WANG
            else -> ZhaiPhase.HUA
        }

        /**
         * 有待账：当前还拽在手里的依赖清单（顺序即 己→物→言）。
         * 空表即「无待」。
         */
        fun pending(hudVisible: Boolean, hasSelection: Boolean, hasCard: Boolean): List<Dependence> {
            val out = ArrayList<Dependence>(3)
            if (hasSelection) out += Dependence.JI
            if (hudVisible) out += Dependence.WU
            if (hasCard) out += Dependence.YAN
            return out
        }

        /** 是否无待（有待账为空）。 */
        fun wuDai(hudVisible: Boolean, hasSelection: Boolean, hasCard: Boolean): Boolean =
            pending(hudVisible, hasSelection, hasCard).isEmpty()

        /**
         * 逍遥度 0..100：有待项每清一条加一档。
         * 100 无待；0 三条全在。整数运算，不涉浮点，断言可逐值对齐。
         */
        fun xiaoyaoDu(hudVisible: Boolean, hasSelection: Boolean, hasCard: Boolean): Int {
            val n = pending(hudVisible, hasSelection, hasCard).size
            return (Dependence.entries.size - n) * 100 / Dependence.entries.size
        }
    }
}