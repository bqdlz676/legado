package io.legado.app.ui.components

import io.legado.app.ui.book.read.ink.D20ThemePresets
import io.legado.app.ui.book.read.ink.NightPaper
import kotlin.math.pow

/**
 * 阅读底色预设 · 组件层颜色 token 映射（X81）。
 *
 * 〔单源口径〕亮档四值逐字回源 X63 注册表
 * `ui/book/read/ink/D20ThemePreset.kt`（`D20ThemePresets`）：本件只按 id 把注册表纸 / 墨 / 金 /
 * 次阶四值转发成组件层 token，不在此内联手挑亮档 hex；夜档四值不在此手挑暗 hex，
 * 与 X63 夜档同走 `NightPaper.derive`（日纸纸底 / 墨色同色相压明度派生），两侧入参与算式一致、
 * 输出逐值对账。本件不另造第二套主题体系，只把既有预设翻译成组件层可消费的纯 JVM token
 *（Long / Int，不引用 Compose 与 Android 类型，可进普通单测）。页层正文渲染（`page/provider/`
 * 等）从这里取色，未设预设或字段坏值时回落调用方原有常量。
 *
 * 〔反向依赖说明〕本层常规不反向依赖 ink；例外是两个纯 JVM 件：`NightPaper` 派生算式核心，
 * 以及 `D20ThemePresets` 预设注册表（纯 Long / Boolean 数据，无 Android / Compose / 状态依赖）。
 * 夜档纸墨次金由 NightPaper 算出，亮档四值由注册表转发，本件不复制第二份公式或色值。
 *
 * 〔四值语义〕
 *  - [ReaderColorPresetToken.paper] 页面底色（纸面）；
 *  - [ReaderColorPresetToken.ink] 正文 / 标题墨色；
 *  - [ReaderColorPresetToken.gold] 金饰（描边 / 金线 / 辉光 / 强调标记，不排正文）；
 *  - [ReaderColorPresetToken.muted] 次阶注释 / 说明文字色。
 *
 * 〔边界〕任何 null / 空白 / 未登记 id / 损坏字段一律回落 [ReaderColorPresets.DEFAULT]，
 * 不在取色路径抛异常；取色访问器在字段缺省时返回 `null`，由调用方回落旧值。
 */

/** 单套阅读底色预设的不可变颜色 token（0xAARRGGBB Long）。 */
data class ReaderColorPresetToken(
    /** 持久化与注册表用稳定 id（与 X63 预设 id 一致，不改文案）。 */
    val id: String,
    /** 面板展示名（中文）。 */
    val label: String,
    /** 纸色（页面底色）。 */
    val paper: Long,
    /** 墨色（正文 / 标题文字）。 */
    val ink: Long,
    /** 金饰（描边 / 辉光 / 强调标记）。 */
    val gold: Long,
    /** 次阶（注释 / 说明文字）。 */
    val muted: Long,
    /** 是否深色档：页层据此判断明暗派生。 */
    val isDark: Boolean,
    /** 深金变体：亮纸基础金对比度不足时压深取用；无可用变体为 null。 */
    val goldDeep: Long? = null,
    /** 浅金变体：暗纸基础金对比度不足时提亮取用；无可用变体为 null。 */
    val goldLight: Long? = null,
) {

    /** 纸色 ARGB Int；alpha 为 0（坏值）时回落 null，由调用方取旧底色。 */
    fun paperArgb(): Int? = paper.takeIf { it and 0xFF000000L != 0L }?.toArgbInt()

    /** 墨色 ARGB Int；坏值回落 null。 */
    fun inkArgb(): Int? = ink.takeIf { it and 0xFF000000L != 0L }?.toArgbInt()

    /** 金饰 ARGB Int；坏值回落 null。 */
    fun goldArgb(): Int? = gold.takeIf { it and 0xFF000000L != 0L }?.toArgbInt()

    /** 次阶 ARGB Int；坏值回落 null。 */
    fun mutedArgb(): Int? = muted.takeIf { it and 0xFF000000L != 0L }?.toArgbInt()

    private fun Long.toArgbInt(): Int = (this and 0xFFFFFFFFL).toInt()
}

/** 四套底色预设注册表：组件层唯一取用处；色值与 X63 `D20ThemePresets` 逐值对账。 */
object ReaderColorPresets {

    /**
     * 夜纸派生结果：入参为日纸真源纸底 / 正文墨 / 暖金（[ComponentPalette] 主 token），
     * 与 ink 层 X63 夜档同一算式同一入参；两套注册表夜档值必须逐值一致，改日纸真源时两侧跟随复算。
     */
    private val nightPalette = NightPaper.derive(
        ComponentPalette.BG_PAGE,
        ComponentPalette.TEXT_PRIMARY,
        ComponentPalette.BRAND_GOLD,
    )

    /**
     * 绢帛暖白（默认）：四值转发 X63 注册表 [D20ThemePresets.SILK_WARM_WHITE]（注册表绑定宣纸素白
     * 皮肤槽位），本件不内联手挑亮档 hex；深金变体沿用组件层共享深金 [ComponentPalette.BRAND_GOLD_DEEP]。
     */
    val SILK_WARM_WHITE: ReaderColorPresetToken = ReaderColorPresetToken(
        id = "silk_warm_white",
        label = D20ThemePresets.SILK_WARM_WHITE.label,
        paper = D20ThemePresets.SILK_WARM_WHITE.paper,
        ink = D20ThemePresets.SILK_WARM_WHITE.ink,
        gold = D20ThemePresets.SILK_WARM_WHITE.gold,
        muted = D20ThemePresets.SILK_WARM_WHITE.muted,
        isDark = D20ThemePresets.SILK_WARM_WHITE.isDark,
        goldDeep = ComponentPalette.BRAND_GOLD_DEEP,
    )

    /** 夜读墨黑：日纸同色相派生夜纸；金饰随日金，次阶派生；无独立浅金变体（派生金饰已达 ≥3:1）。 */
    val NIGHT_INK_BLACK: ReaderColorPresetToken = ReaderColorPresetToken(
        id = "night_ink_black",
        label = "夜读墨黑",
        paper = nightPalette.paper,
        ink = nightPalette.ink,
        gold = nightPalette.accent,
        muted = nightPalette.secondary,
        isDark = true,
        goldLight = null,
    )

    /**
     * 青灯石青：四值转发 X63 注册表 [D20ThemePresets.LAMP_STONE_BLUE]（注册表绑定青瓷夜雨皮肤槽位），
     * 本件不内联手挑亮档 hex；深金变体沿用组件层共享深金 [ComponentPalette.BRAND_GOLD_DEEP]。
     */
    val LAMP_STONE_BLUE: ReaderColorPresetToken = ReaderColorPresetToken(
        id = "lamp_stone_blue",
        label = D20ThemePresets.LAMP_STONE_BLUE.label,
        paper = D20ThemePresets.LAMP_STONE_BLUE.paper,
        ink = D20ThemePresets.LAMP_STONE_BLUE.ink,
        gold = D20ThemePresets.LAMP_STONE_BLUE.gold,
        muted = D20ThemePresets.LAMP_STONE_BLUE.muted,
        isDark = D20ThemePresets.LAMP_STONE_BLUE.isDark,
        goldDeep = ComponentPalette.BRAND_GOLD_DEEP,
    )

    /**
     * 宣纸旧黄：旧纸黄底 + 深褐墨；金饰压深 #9A7428，次阶棕褐 #6B5836。
     *
     * 〔口径未收口，只登记判定〕X63 注册表 [D20ThemePresets.AGED_XUAN_PAPER] 目前与绢帛共用宣纸素白
     * 皮肤槽（paper `#F6F1E6` / ink `#221D15` / gold `#A8823C` / muted `#554C3D`），并无独立旧黄纸色槽；
     * 本件四值是旧黄观感目前唯一在手的取值，故暂不向 X63 素白槽转发——转发会把旧黄纸面改成素白、
     * 把观感改丢。待皮肤批次为旧黄单独立槽、X63 绑定该槽后，再按绢帛 / 青灯同口径按字段转发收口。
     * 深金变体沿用组件层共享深金 [ComponentPalette.BRAND_GOLD_DEEP]，不再内联同值字面量。
     */
    val AGED_XUAN_PAPER: ReaderColorPresetToken = ReaderColorPresetToken(
        id = "aged_xuan_paper",
        label = "宣纸旧黄",
        paper = 0xFFEFE2BDL,
        ink = 0xFF352617L,
        gold = 0xFF9A7428L,
        muted = 0xFF6B5836L,
        isDark = false,
        goldDeep = ComponentPalette.BRAND_GOLD_DEEP,
    )

    /** 全部预设；顺序即面板陈列顺序（与 X63 一致）。 */
    val ALL: List<ReaderColorPresetToken> = listOf(
        SILK_WARM_WHITE,
        NIGHT_INK_BLACK,
        LAMP_STONE_BLUE,
        AGED_XUAN_PAPER,
    )

    /** 默认预设：绢帛暖白（契约基线）。 */
    val DEFAULT: ReaderColorPresetToken = SILK_WARM_WHITE

    /** 按 id 取预设；null / 空白 / 未登记 id / 损坏值一律回落 [DEFAULT]。 */
    fun byId(id: String?): ReaderColorPresetToken =
        ALL.firstOrNull { it.id == id?.trim() } ?: DEFAULT
}

/**
 * 预设状态流（X81）：持有当前预设 id，向页层订阅者广播切换。
 *
 * 〔为什么是状态流而不是重绘 / 重启屏〕正文墨色缓存在共享 `TextPaint`（`ChapterProvider`
 * 的 contentPaint / titlePaint），单纯 `invalidate()` 只重绘当前帧、不会换共享 Paint 的颜色；
 * 重启 Activity 代价大且丢阅读位置。状态流在既有 `upStyle()` / `upBg()` 链路上换色：订阅者
 * 收到回调后重跑样式 / 背景刷新，不重建引擎、不丢章节位置。
 *
 * 〔分层〕本件是纯 JVM 状态持有者，不引用 Compose / Android 类型；当前预设 id 由页层从
 * 既有控制器（ink 层 `D20PresetController`）拉取后 [sync] 对齐，components 层不反向依赖 ink。
 */
object ReaderColorPresetState {

    @Volatile
    private var currentId: String = ReaderColorPresets.DEFAULT.id

    private val listeners = mutableListOf<(ReaderColorPresetToken) -> Unit>()

    /** 当前预设（坏值回落默认绢帛暖白）。 */
    val current: ReaderColorPresetToken
        get() = ReaderColorPresets.byId(currentId)

    /**
     * 对齐外部控制器的当前预设 id；null / 空白 / 未登记值回落默认。
     * @return true 表示预设发生了切换（已通知订阅者）；false 表示同值幂等空操作。
     */
    fun sync(id: String?): Boolean {
        val next = ReaderColorPresets.byId(id).id
        if (next == currentId) return false
        currentId = next
        notifyListeners()
        return true
    }

    /** 订阅预设切换回调；回调内传入新预设 token。 */
    fun addListener(listener: (ReaderColorPresetToken) -> Unit) {
        synchronized(listeners) { listeners.add(listener) }
    }

    /** 取消订阅；未注册的监听者移除为空操作。 */
    fun removeListener(listener: (ReaderColorPresetToken) -> Unit) {
        synchronized(listeners) { listeners.remove(listener) }
    }

    // 不能叫 notify()：object 隐式继承 Any/Java Object 的 final notify()，同名即 JVM 签名撞车（Accidental override）。
    private fun notifyListeners() {
        val token = current
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it(token) }
    }

    // ── 取色访问器：字段坏值返回 null，调用方回落旧常量 ──

    /** 纸面底色覆盖值；无可用预设字段时 null。 */
    fun paperColor(): Int? = current.paperArgb()

    /** 正文 / 标题墨色覆盖值；无可用字段时 null。 */
    fun inkColor(): Int? = current.inkArgb()

    /** 金饰 / 强调标记覆盖值；无可用字段时 null。 */
    fun goldColor(): Int? = current.goldArgb()

    /**
     * 金饰对比度裁决后的取色（X95）。
     *
     * 〔判据〕金饰只作描边 / 金线 / 辉光 / 强调标记，不排正文，门槛取 WCAG 非文本 AA
     * [GOLD_NON_TEXT_AA]（3.0，边线 / 图形档，不套正文 4.5）。
     * 〔变体规则〕基础金与纸色对比度达标 → 基础金；不达标时亮纸压深金 [ReaderColorPresetToken.goldDeep]、
     * 暗纸提浅金 [ReaderColorPresetToken.goldLight]；变体缺省或仍不达标一律回落基础金，不出空色。
     */
    fun goldResolvedArgb(): Int? {
        val token = current
        val base = token.goldArgb() ?: return null
        val paper = token.paperArgb() ?: return base
        if (contrastRatio(token.gold, token.paper) >= GOLD_NON_TEXT_AA) return base
        val variant = if (token.isDark) token.goldLight else token.goldDeep
        val variantLong = variant ?: return base
        if (contrastRatio(variantLong, token.paper) >= GOLD_NON_TEXT_AA) {
            return (variantLong and 0xFFFFFFFFL).toInt()
        }
        return base
    }

    /** 次阶注释 / 说明文字覆盖值；无可用字段时 null。 */
    fun mutedColor(): Int? = current.mutedArgb()
}

/** 金饰（描边 / 图形 / 辉光）WCAG 非文本 AA 门槛；不套正文 4.5。 */
private const val GOLD_NON_TEXT_AA: Double = 3.0

/**
 * WCAG 2.1 相对亮度对比度 `(L_light + 0.05) / (L_dark + 0.05)`；alpha 忽略按不透明处理。
 * 纯 JVM 内联，不依赖组件 / ink 层其他件。
 */
private fun contrastRatio(fg: Long, bg: Long): Double {
    val light = maxOf(relativeLuminance(fg), relativeLuminance(bg))
    val dark = minOf(relativeLuminance(fg), relativeLuminance(bg))
    return ((light + 0.05) / (dark + 0.05)).coerceIn(1.0, 21.0)
}

private fun relativeLuminance(argb: Long): Double {
    val r = channel(argb, 16)
    val g = channel(argb, 8)
    val b = channel(argb, 0)
    return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
}

private fun channel(argb: Long, shift: Int): Double = ((argb ushr shift) and 0xFF) / 255.0

private fun linearize(c: Double): Double =
    if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
