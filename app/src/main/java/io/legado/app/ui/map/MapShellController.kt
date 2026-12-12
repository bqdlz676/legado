package io.legado.app.ui.map

/**
 * 地图视图枚举（五槽）：球面地球仪 / 平面墨卡托 / 穿越推演 / 沙盘 / 星空天球。
 *
 * [label] 是顶栏中文短签，直接供切换 chip 文案；顺序即顶栏从左到右陈列顺序，
 * 新增第四模只在本枚举追加一行，壳层与单测都从这里取，不另造一份标签表。
 */
enum class MapMode(val label: String) {
    /** 球面：3D 地球仪自绘壳 [io.legado.app.ui.map.globe.host.GlobeScreenHost]。 */
    GLOBE("球面"),

    /** 平面：墨卡托瓦片链，既有平面地图入口 [io.legado.app.ui.main.PlaceMapActivity]。 */
    PLANAR("平面"),

    /** 穿越：四渡赤水推演自绘壳 [io.legado.app.ui.map.crossing.shell.CrossingCampaignShell]。 */
    CROSSING("穿越"),

    /**
     * 沙盘：3D 地形沙盘自绘壳 [io.legado.app.ui.map.sandbox.SandboxScreenHost]（D17 第三视图）。
     * 为什么并进本壳而不新立 Activity：契约 211 要求单壳四视图切换，另起顶层入口就断了姿态保留。
     */
    SANDBOX("沙盘"),

    /**
     * 星空：天球星空（N-019 第四视图），复用 [io.legado.app.ui.map.globe.host.GlobeScreenHost]，
     * 差别只在进来时先 enterSky：同一 canvas 两态，不新增 draw pass、不复制渲染器。
     */
    SKY("星空"),
}

/**
 * 单模初始化结果态。
 *
 * - [Pending]：尚未装配；
 * - [Ok]：入口就位，可成图；
 * - [Failed]：初始化抛错，携带可读文案，壳层在该模内容区出错误条，允许切回其他模。
 *
 *  sealed 四态口径与瓦片链四态一致：缺态显式落位，不返 null、不猜降级。
 */
sealed interface ModeOutcome {

    /** 尚未装配：首帧未渲染到该模。 */
    object Pending : ModeOutcome

    /** 入口就位。 */
    object Ok : ModeOutcome

    /** 装配失败：[message] 给用户可读兜底文案，不带堆栈。 */
    data class Failed(val message: String) : ModeOutcome
}

/**
 * 五槽宿主纯 JVM 状态机（平台无关，可直接跑普通 JVM 单测）。
 *
 * 职责只收三件事：当前模式、各模保留标记、各模初始化结果与读数快照；不持有
 * Compose / Android 类型，渲染层（[MapShellActivity] 壳）按本状态机回填 UI。
 *
 * 保留口径（切走再切回不重置的纯判定）：
 * 1. 切换只改 [current]，不清空其他模式的读数与结果；
 * 2. 进过一次的模式记入 [retained]，渲染层据此让该模实例留在组合树里不重建；
 * 3. 某模失败只记自己的 [ModeOutcome.Failed]，不连带把另两模判坏。
 *
 * 适用条件：读数 [readouts] 由壳层每帧 / 交互后回填整数（如帧号、回合、瓦片计数），
 * 状态机本身不读系统时钟，单测喂固定值断言。
 */
class MapShellController(initial: MapMode = MapMode.GLOBE) {

    /** 当前选中模式；对外只读，切换只走 [select]。 */
    var current: MapMode = initial
        private set

    /** 各模初始化结果；缺省 Pending。 */
    private val outcomes: MutableMap<MapMode, ModeOutcome> =
        MapMode.entries.associateWith { ModeOutcome.Pending }.toMutableMap()

    /** 已进入过的模式集合：保留标记，切回不重建实例的判定依据。 */
    private val retained: MutableSet<MapMode> = mutableSetOf(initial)

    /** 各模最近一次读数快照（壳层回填；切走不清，切回读到的仍是走时的值）。 */
    private val readouts: MutableMap<MapMode, Int> = mutableMapOf()

    /**
     * 切到 [mode]：记录当前模并把它标为保留；不清其他模的读数 / 结果。
     * 重复点当前模是幂等的：只刷新保留标记，不产生重置副作用。
     */
    fun select(mode: MapMode) {
        current = mode
        retained += mode
    }

    /** 回填某模初始化结果；Failed 文案由调用方兜底截断，状态机不二次加工。 */
    fun markOutcome(mode: MapMode, outcome: ModeOutcome) {
        outcomes[mode] = outcome
    }

    /** 读某模结果态；未登记回 Pending，不返 null。 */
    fun outcomeFor(mode: MapMode): ModeOutcome = outcomes[mode] ?: ModeOutcome.Pending

    /** 该模是否已进入过（保留判定）。 */
    fun isRetained(mode: MapMode): Boolean = mode in retained

    /** 回填某模读数快照；同模重复回填覆盖，不累计。 */
    fun recordReadout(mode: MapMode, value: Int) {
        readouts[mode] = value
    }

    /** 读某模最近读数；未回填返 null，由壳层决定占位文案，不臆造 0。 */
    fun readoutFor(mode: MapMode): Int? = readouts[mode]

    /** 全部失败模式集合；空集表示五槽均未装配失败。 */
    fun failedModes(): Set<MapMode> =
        outcomes.filterValues { it is ModeOutcome.Failed }.keys.toSet()

    /**
     * 某模失败时，其余两模是否仍独立可用（未被连带判坏）。
     * 用途：兜底闸口确认单模初始化崩溃不会把宿主整页拖垮，另两模照常可切可渲染。
     */
    fun siblingsStillUsable(failed: MapMode): Boolean =
        MapMode.entries.filter { it != failed }.all { outcomeFor(it) !is ModeOutcome.Failed }

    /** 当前模最近读数；未回填回 0（顶栏读数条占位口径，不抛）。 */
    fun currentReadout(): Int = readouts[current] ?: 0
}
