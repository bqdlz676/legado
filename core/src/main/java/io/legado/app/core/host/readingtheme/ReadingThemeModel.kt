package io.legado.app.core.host.readingtheme

/**
 * 阅读主题种类：日间 / 夜间 / 纸墨 / 护眼 / 纯黑 OLED。
 *
 * 封闭枚举，不向外部暴露字符串解析；未知回落口径收口在 [ReadingThemeModel] 伴生表内。
 */
enum class ThemeKind {
    /** 日间：暖白底深字。 */
    DAY,

    /** 夜间：深底浅字。 */
    NIGHT,

    /** 纸墨：宣纸色底棕字。 */
    PAPER,

    /** 护眼：淡绿底墨绿字。 */
    EYE_CARE,

    /** 纯黑：OLED 全黑底浅字。 */
    AMOLED,
}

/**
 * 主题调色板（不可变值对象）。
 *
 * @property bg 底色 ARGB 打包整数。
 * @property fg 字色 ARGB 打包整数。
 * @property accent 强调色 ARGB 打包整数。
 * @property contrast 字底对比度比值；合规门槛见 [ReadingThemeModel.MIN_CONTRAST]。
 */
data class ThemePalette(
    val bg: Int,
    val fg: Int,
    val accent: Int,
    val contrast: Float,
)

/**
 * 阅读主题快照（不可变，外部只读）。
 *
 * @property kind 当前主题种类。
 * @property palette 当前生效调色板；[ReadingThemeEvent.Override] 只改本字段，不改 [kind]。
 * @property autoNight 是否启用随光感自动切夜；关闭后光感事件一律被忽略。
 */
data class ThemeState(
    val kind: ThemeKind,
    val palette: ThemePalette,
    val autoNight: Boolean,
)

/**
 * 主题事件封闭集合：视觉侧只负责把用户选择 / 光感读数翻译成事件，迁移规则收口在
 * [ReadingThemeHost]。
 */
sealed interface ReadingThemeEvent {

    /** 显式切换主题种类；同种类重复下发幂等，不计切换。 */
    data class SetKind(val kind: ThemeKind) : ReadingThemeEvent

    /** 开关自动夜间；关闭后 [LightLevel] 全部被忽略。 */
    data class AutoNight(val on: Boolean) : ReadingThemeEvent

    /** 光感读数（lux 整数，由传感器事件携带，Host 不取系统时钟）。 */
    data class LightLevel(val lux: Int) : ReadingThemeEvent

    /** 覆盖调色板：只改颜色，不改主题种类；对比度不足 4.5 计 lowContrast。 */
    data class Override(val palette: ThemePalette) : ReadingThemeEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : ReadingThemeEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class ThemeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 未知种类回落 / 非法光感 / 非数值对比度。 */
    INVALID,

    /** 光感落在滞回中间区间，未切换。 */
    HYSTERESIS,

    /** 覆盖调色板对比度低于合规门槛。 */
    LOW_CONTRAST,

    /** 自动夜间已关闭，光感事件被忽略。 */
    IGNORED,

    /** 同种类重复切换，幂等未落位。 */
    IDEMPOTENT,

    /** 事件被拒收。 */
    REJECTED,
}

/**
 * 宿主显式状态：
 * - [Ready] 常规；
 * - [Degraded] 出现过非法种类 / 低对比覆盖；
 * - [Empty] 尚未取到任何光感读数；
 * - [Failed] 不变量被破坏（非法光感、非数值对比度等）。
 */
enum class ThemeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 主题内置调色板表与口径常量（数值写死在本文件，不读外部资源）。
 */
object ReadingThemeModel {

    /** 合规对比度门槛：字底对比度比值 ≥ 4.5。 */
    const val MIN_CONTRAST: Float = 4.5f

    /** 自动夜间下限：lux 低于此值切夜间。 */
    const val NIGHT_LUX: Int = 20

    /** 自动夜间上限：lux 高于此值切回日间；[NIGHT_LUX, DAY_LUX] 之间为滞回区间。 */
    const val DAY_LUX: Int = 120

    /** 日间内置调色板（写死，不读外部）。 */
    val DayPalette: ThemePalette = ThemePalette(
        bg = 0xFFFAFAFA.toInt(),
        fg = 0xFF1A1A1A.toInt(),
        accent = 0xFFB8860B.toInt(),
        contrast = 12.0f,
    )

    /** 夜间内置调色板（写死，不读外部）。 */
    val NightPalette: ThemePalette = ThemePalette(
        bg = 0xFF121212.toInt(),
        fg = 0xFFE0E0E0.toInt(),
        accent = 0xFFD4A24C.toInt(),
        contrast = 11.5f,
    )

    /** 纸墨内置调色板（写死，不读外部）。 */
    val PaperPalette: ThemePalette = ThemePalette(
        bg = 0xFFF3EAD3.toInt(),
        fg = 0xFF3B2F1E.toInt(),
        accent = 0xFF8C6A2F.toInt(),
        contrast = 10.2f,
    )

    /** 护眼内置调色板（写死，不读外部）。 */
    val EyeCarePalette: ThemePalette = ThemePalette(
        bg = 0xFFE8F0E3.toInt(),
        fg = 0xFF26331F.toInt(),
        accent = 0xFF5E8C4E.toInt(),
        contrast = 9.6f,
    )

    /** 纯黑 OLED 内置调色板（写死，不读外部）。 */
    val AmoledPalette: ThemePalette = ThemePalette(
        bg = 0xFF000000.toInt(),
        fg = 0xFFE8E8E8.toInt(),
        accent = 0xFFC9A227.toInt(),
        contrast = 14.0f,
    )

    /** 五种主题 → 内置调色板查表。 */
    val Builtin: Map<ThemeKind, ThemePalette> = mapOf(
        ThemeKind.DAY to DayPalette,
        ThemeKind.NIGHT to NightPalette,
        ThemeKind.PAPER to PaperPalette,
        ThemeKind.EYE_CARE to EyeCarePalette,
        ThemeKind.AMOLED to AmoledPalette,
    )

    /** 查表取内置调色板；表外防御性回落日间（判据①）。 */
    fun paletteFor(kind: ThemeKind): ThemePalette = Builtin[kind] ?: DayPalette

    /** 该种类是否有内置调色板；表外为 false。 */
    fun hasBuiltin(kind: ThemeKind): Boolean = Builtin.containsKey(kind)
}
