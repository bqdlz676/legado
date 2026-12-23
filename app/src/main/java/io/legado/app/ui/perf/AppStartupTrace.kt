package io.legado.app.ui.perf

/**
 * 启动分段打点（纯 JVM 层，零 Android 依赖）。
 *
 * 为什么要分段而不是只报一个"冷启 1.2 秒"：一个总数没法定位。切片的红线是分段的——
 * 冷启 ≤1.2s、首屏 <400ms、动画窗 2800ms（切片-08:50-52）。红线分段，测量就必须分段，
 * 否则超了也不知道超在字体、字典预热还是首帧绘制上。
 *
 * 为什么用 `System.nanoTime()`：单调时钟，不受用户改系统时间影响。
 * 为什么"进程起"要外部喂：进程内拿不到真正的进程创建时刻，Android 上只有
 * `Process.getStartUptimeMillis()`（API 24+）能反推。本类不引 Android，改为由调用方
 * 用 [seedProcessStartUptimeMs] 注入同一时基下的起点；注入不到就把第一段记为未知（null），
 * 不许用 0 冒充"进程起就是 onCreate 首行"——那会把冷启测得比真实值小 100~300ms。
 *
 * 为什么每次 mark 幂等：`onCreate` 可能因配置变更重入，Activity 也可能重建；
 * 只记第一次，才能保证"首个 Activity.onCreate"真的是首个。
 *
 * 为什么关闭时零开销：[mark] 首行只读一个布尔；未开启时不取时间戳、不写数组。
 */
object AppStartupTrace {

    /** 六个打点。顺序即启动时序，不许乱序插入。 */
    enum class Mark(val label: String) {
        /** 进程创建（外部注入 `Process.getStartUptimeMillis()` 换算后的 ns）。 */
        PROCESS_START("进程起"),

        /** `App.onCreate` 第一行。 */
        APP_ONCREATE_ENTER("App.onCreate 进入"),

        /** `App.onCreate` 主线程同步段结束（协程 launch 已全部派出）。 */
        APP_ONCREATE_MAIN_DONE("App.onCreate 主线程段末"),

        /** 首个 Activity 的 `onCreate` 进入。 */
        FIRST_ACTIVITY_CREATE("首个 Activity.onCreate"),

        /** 启动动画首帧（`SplashScene` 首次绘制完成）。 */
        SPLASH_FIRST_FRAME("splash 首帧"),

        /** 书架首帧（阅读入口可用）。 */
        SHELF_FIRST_FRAME("书架首帧"),
    }

    private val marksNs = LongArray(Mark.entries.size) { UNSET }

    /** 采样开关：默认关闭，线上零开销。 */
    @Volatile
    var enabled: Boolean = false

    private const val UNSET = -1L

    /**
     * 记一个打点。幂等：同一 Mark 只保留首次时刻。
     * 关闭时零开销；`nowNs` 可由调用方传入以便单测注入。
     */
    @Synchronized
    fun mark(mark: Mark, nowNs: Long = System.nanoTime()) {
        if (!enabled) return
        val i = mark.ordinal
        if (marksNs[i] == UNSET) marksNs[i] = nowNs
    }

    /**
     * 注入进程起点（与 [System.nanoTime] 同一时基的纳秒值）。
     * 拿不到就**不要调**，[segmentMs] 会如实返回 null。
     */
    @Synchronized
    fun seedProcessStartUptimeMs(processStartUptimeMs: Long, nowUptimeMs: Long) {
        if (!enabled) return
        if (processStartUptimeMs < 0 || nowUptimeMs < processStartUptimeMs) return
        val deltaNs = (nowUptimeMs - processStartUptimeMs) * 1_000_000L
        marksNs[Mark.PROCESS_START.ordinal] = System.nanoTime() - deltaNs
    }

    /**
     * 两段之间的毫秒数；任一端未打点则返回 null（不许拿 0 冒充）。
     */
    @Synchronized
    fun segmentMs(from: Mark, to: Mark): Long? {
        val a = marksNs[from.ordinal]
        val b = marksNs[to.ordinal]
        if (a == UNSET || b == UNSET || b < a) return null
        return (b - a) / 1_000_000L
    }

    /**
     * 全部分段（相邻两 Mark 一段）。未打点的段值为 null，保持顺序，便于逐行打印与对账。
     */
    @Synchronized
    fun segments(): List<Pair<String, Long?>> {
        val entries = Mark.entries
        val out = ArrayList<Pair<String, Long?>>(entries.size - 1)
        for (i in 1 until entries.size) {
            val name = "${entries[i - 1].label} → ${entries[i].label}"
            out += name to segmentMs(entries[i - 1], entries[i])
        }
        return out
    }

    /** 供 logcat / 文档逐行粘贴的单行文本；缺段写 `-`，不写 0。 */
    fun reportLine(): String = segments().joinToString(" ｜ ") { (name, ms) ->
        "$name=${ms?.let { "${it}ms" } ?: "-"}"
    }

    /** 复测起点复位（只清时刻，不动开关）。 */
    @Synchronized
    fun reset() {
        java.util.Arrays.fill(marksNs, UNSET)
    }
}
