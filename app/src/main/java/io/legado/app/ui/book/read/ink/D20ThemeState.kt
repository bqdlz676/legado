package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.help.candlelight.CandlelightAmbience
import io.legado.app.help.candlelight.CandlelightAxis
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.help.candlelight.CandlelightTuning
import kotlin.jvm.JvmName

/**
 * D20 阅读主题 · 壳层状态（交付 2 接线）。
 *
 * 持有当前主题档位 [ReaderTheme]；偏好持久化由宿主灌入 [onPersist] 回调，本类不碰
 * SharedPreferences。色板 / 烛光 / 暗角开关口径全部在基线 [ReaderTheme] 枚举内，
 * 状态层不另造色值。
 *
 * 烛光观感（patch2xx-烛光观感 追加）：本类同时持有三参数 [CandlelightParams]。
 * 放在这里的理由 —— 面板（`D20ReaderOptionsSheet`）与渲染（`InkReaderBook` → `InkReaderShell`）
 * 两侧都只拿到同一个 `controller.themeState`，主题与烛光是同一件「外观」事，**不另立第二个真值**。
 * 门禁（暗色 / 纯黑关烛光、无暗角主题归零暗角）在 [CandlelightTuning.gate] 内，本类不重复判。
 *
 * 环境光档：[ambience]（固定 / 自适应）是用户偏好，经 [onPersistAmbience] 落盘；
 * [ambientLevel] 是宿主喂入的环境亮度（系统亮度归一，0..1），**不是偏好、不落盘**，
 * 只参与门禁后的有效 brightness 调制。
 *
 * 读数口径：切主题不改写用户三参数（面板读数取 [candle] 原值）；ambience 只影响
 * `candleFor()` 返回的有效 brightness，不改写用户设定值。
 *
 * 兜底：档位名缺失 / 非法由 [ReaderTheme.byLabel] 回落纸白；烛光裸串认不出回落 [CandlelightTuning.DEFAULT]。
 *
 * 构造参数顺序：[onPersist] 排在最后 —— 既有单测以尾随 lambda 传入主题回调，
 * Kotlin 尾随 lambda 绑定最后一个参数，置尾才能保持旧调用源码兼容；其余回调均带缺省值。
 */
class D20ThemeState(
    initial: ReaderTheme,
    initialCandle: CandlelightParams = CandlelightTuning.DEFAULT,
    private val onPersistCandle: (CandlelightParams) -> Unit = {},
    initialAmbience: CandlelightAmbience = CandlelightAmbience.FIXED,
    private val onPersistAmbience: (CandlelightAmbience) -> Unit = {},
    private val onPersist: (ReaderTheme) -> Unit = {},
) {
    var kind by mutableStateOf(initial)
        private set

    /** 当前主题实例（基线枚举自带色板与光影开关口径）。 */
    val theme: ReaderTheme get() = kind

    /** 用户设定的烛光三参数（未套主题门禁的「原值」，面板读数用）。 */
    var candle by mutableStateOf(initialCandle)
        private set

    /** 环境光模式偏好：固定不随环境光衰减；自适应按环境亮度反向调暖光。 */
    var ambience by mutableStateOf(initialAmbience)
        private set

    /** 环境亮度 0..1（系统亮度归一，宿主喂入；非偏好、不落盘）。 */
    var ambientLevel by mutableStateOf(0f)
        private set

    /** 切换档位并通知宿主落偏好。 */
    fun select(theme: ReaderTheme) {
        kind = theme
        onPersist(theme)
    }

    /** 由偏好裸串切换；非法值回落纸白，不抛异常。 */
    fun selectName(raw: String?) {
        select(ReaderTheme.byLabel(raw?.trim().orEmpty()))
    }

    /**
     * 当前主题下的**有效**烛光参数（渲染层唯一入口）：
     * 暗色 / 纯黑 → 整层关闭；无暗角主题 → 暗角归零、暖光保留；
     * 自适应档再按 [ambientLevel] 调制有效 brightness。
     */
    fun candleFor(theme: ReaderTheme = kind): CandlelightParams =
        CandlelightTuning.gateWithAmbience(
            candle,
            theme.showCandlelight,
            theme.showVignette,
            ambience,
            ambientLevel,
        )

    /** 单轴步进（面板 ± 按钮）；到边界停住。 */
    fun stepCandle(axis: CandlelightAxis, delta: Float = CandlelightTuning.STEP) {
        setCandle(CandlelightTuning.stepAxis(candle, axis, delta))
    }

    /** 绝对设定某轴（预设 / 回灌）；越界夹取。 */
    fun setCandleAxis(axis: CandlelightAxis, value: Float) {
        setCandle(CandlelightTuning.withAxis(candle, axis, value))
    }

    /**
     * 面板总开关（第 7 波 D57）：浅色纸面上想"彻底关掉烛光"，原来只能切到暗色 / 纯黑主题
     * —— 那会连纸色一起换掉，代价太大。这里给一条干净的路。
     *
     * 语义（**不撒谎**）：关 = 按既有串契约写 `e0`（`normalize(false, …)` 把 b/v/g 清零、
     * 暖度保留 0.5），所以关掉会**丢掉三轴的值**；再打开回到**标准档**，不是"恢复你上次调的"。
     * 面板文案必须照这个说，不能写成"关掉后原样恢复"。
     *
     * 与 `theme.showCandlelight` 的关系：**取与**。暗色 / 纯黑主题下开关本身不可用，
     * 打开它也画不出东西 —— 面板会把开关置为停用并说明原因。
     */
    fun setCandleEnabled(enabled: Boolean) {
        if (candle.enabled == enabled) return
        setCandle(
            if (enabled) {
                // 关态已经把轴值按契约清零，没有任何可恢复的原值 → 回标准档，且这是唯一诚实的选择。
                CandlelightTuning.DEFAULT
            } else {
                CandlelightParams.normalize(
                    false,
                    candle.brightness,
                    candle.warmth,
                    candle.vignette,
                    candle.grain,
                )
            },
        )
    }

    /** 整档替换 + 落偏好；与原值相同不重复写盘。 */
    @JvmName("applyCandleJvm")
    fun setCandle(next: CandlelightParams) {
        if (next == candle) return
        candle = next
        onPersistCandle(next)
    }

    /**
     * 偏好回灌（宿主进阅读页时喂一次）：只认能解析的裸串。
     * 键缺失 / 认不出时**保持当前值**；本方法自己**不写盘**。
     *
     * 但要知道宿主那侧的行为（不是本类的bug，是刻意的自愈）：宿主 `InkReaderBook` 的写穿 effect
     * 会在回灌完成后把"当前生效值"落盘一次。所以**坏串 / 空串会被覆盖成标准档**——
     * 这是有意的：留着一串谁也解析不了的值毫无用处，自愈成"标准"比永久残留坏值对用户更好。
     * 若哪天要"原样保留用户存的坏串"，必须先删掉那条写穿 effect，二者不能同时存在。
     */
    fun restoreCandle(raw: String?) {
        val parsed = CandlelightTuning.decode(raw) ?: return
        candle = parsed
    }

    /** 环境光档回灌：只认 `FIXED` / `ADAPTIVE`，认不出保持当前值。 */
    fun restoreAmbience(raw: String?) {
        val name = raw?.trim()
        val parsed = CandlelightAmbience.values().firstOrNull { it.name == name } ?: return
        ambience = parsed
    }

    /** 复原缺省观感（面板「复原」）。 */
    fun resetCandle() {
        setCandle(CandlelightTuning.DEFAULT)
    }

    /** 切换环境光模式；相同值不重复落盘。 */
    @JvmName("applyAmbienceJvm")
    fun setAmbience(next: CandlelightAmbience) {
        if (next == ambience) return
        ambience = next
        onPersistAmbience(next)
    }

    /**
     * 喂入环境亮度（宿主接系统自动亮度 / 传感器归一后调用）。
     * 夹到 0..1；非有限值落 0f。**不落盘** —— 环境量不是用户偏好。
     */
    @JvmName("applyAmbientLevelJvm")
    fun setAmbientLevel(level: Float) {
        ambientLevel = if (level.isFinite()) level.coerceIn(0f, 1f) else 0f
    }
}
