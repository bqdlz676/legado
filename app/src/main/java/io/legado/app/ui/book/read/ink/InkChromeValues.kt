package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ReaderInfoValues
import io.legado.app.model.ReadBook
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * 电量百分比文本的**视觉口径**（patch252-w45-battfmt，纯 JVM 纯枚举，不触 Compose / View / Context）。
 *
 * 三处呈现与口径归属：
 *  - 文本槽 `{电量}`：普通文本渲染槽，可见文本；
 *  - 图标槽壳内数字：`{电量图标数值}` 在电池外壳内叠加的数字；
 *  - 读屏描述：`InkChromeA11y.batteryDescription` 固定「电量 N%」，**独立于视觉口径**，
 *    不在本枚举内切换；读屏必须带单位与语义，二者不同不是 bug。
 *
 * 各格式在三个位置的输出（percent = 72，已夹取到 0..100）：
 *  - [PLAIN_PERCENT]：文本槽 `72%`；图标壳内 `72%`；读屏「电量 72%」（固定，不受本枚举影响）；
 *  - [BARE_NUMBER]：文本槽 `72`；图标壳内 `72`；读屏「电量 72%」（固定，不受本枚举影响）；
 *  - [PREFIXED]：文本槽 `电量 72%`；图标壳内不选用本格式（壳内宽度放不下前缀短语）；
 *    读屏「电量 72%」（固定，不受本枚举影响）。
 */
enum class BatteryTextFormat {
    /** 数字后跟百分号：`72%`。现状文本槽口径。 */
    PLAIN_PERCENT,

    /** 裸数字：`72`。现状图标壳内数字口径。 */
    BARE_NUMBER,

    /** 语义前缀 + 百分比短语：`电量 72%`，仅供宽松文本槽选用。 */
    PREFIXED,
}

/**
 * 六槽真值装配（app 层适配：配置 → 绑定，阅读态 → 占位符真值）。
 *
 * 分工（R5，真值唯一在 `model/ReadBook`）：
 *  - 章 / 页 / 进度 / 章序**只从 [ReadBook] 现读**，不持有第二份镜像，不缓存上一页；
 *  - 槽位类型编号 / 自定义模板 / 页眉页脚模式**只从 [ReadTipConfig] 现读**，与旧
 *    `PageView` 的 `effectiveTemplate(tipHeaderLeftTemplate, tipHeaderLeft)` 同口径；
 *  - 时间由调用方传入时间戳（[of] 的 `nowMs`），电池由调用方传入（[of] 的 `batteryPercent`），
 *    剩余时长由调用方传入标签（[of] 的 `remainLabel`），本件不注册广播、不读系统服务，纯函数可被任意宿主复用。
 *
 * 占位符真值映射（对齐旧 `PageView.setProgress` / `upTime` / `upBattery`）：
 *  - `{书名}` → `ReadBook.book.name`；`{章节}` → 当前章标题；
 *  - `{页码}` → 当前页 1 基页码；`{总页数}` → 章内总页（未完成章前缀 `~`，与旧壳一致）；
 *  - `{阅读进度}` → 章内进度百分比；`{章节序号}` → 1 基章序；`{章节总数}` → `ReadBook.chapterSize`
 *    （总数为 0 或 1 时落空串，章节位置段整段省略）；
 *  - `{时间}` → `HH:mm`；`{电量}` → `nn%`；电量不可用（-1）时 `{电量}` 落空串，不显示假 100%；
 *  - `{剩余时长}` → 调用方传入的剩余时长标签（如 `剩 N 分钟`）。
 */
object InkChromeValues {

    /**
     * 页眉 `{时间}` 默认格式串（旧壳 `AppConst.timeFormat` 的 `HH:mm` 口径）；作为可配置
     * 入口保留，格式化器经 [formatTime] 的 `pattern` 形参接收格式串，不在本件删去该能力。
     */
    const val DEFAULT_TIME_PATTERN: String = "HH:mm"

    /**
     * 取一个全新的 [SimpleDateFormat]（兼容单测 / 旧调用方；每次独立实例）。
     *
     * [SimpleDateFormat] 内部可变且非线程安全；新热路径不再使用它，改走下方不可变
     * [DateTimeFormatter] 缓存，既无共享可变状态，也不再每次格式化都 new 一次。
     */
    internal fun timeFormatter(pattern: String, locale: Locale, zone: TimeZone): SimpleDateFormat =
        SimpleDateFormat(pattern, locale).apply { timeZone = zone }

    /** 页眉时间格式化缓存键：模式 / 区域 / 时区三要素，缺一不可。 */
    private data class TimeKey(val pattern: String, val locale: Locale, val zoneId: String)

    /** DateTimeFormatter 不可变且线程安全，按三要素缓存即可跨线程复用，无 ThreadLocal 滞留问题。 */
    private val formatterCache = java.util.concurrent.ConcurrentHashMap<TimeKey, java.time.format.DateTimeFormatter>()

    private fun cachedFormatter(pattern: String, locale: Locale, zone: TimeZone): java.time.format.DateTimeFormatter =
        formatterCache.getOrPut(TimeKey(pattern, locale, zone.id)) {
            java.time.format.DateTimeFormatter.ofPattern(pattern, locale)
                // ofPattern 默认拉丁数字；对齐 SimpleDateFormat 的 Locale 数字系统（ar-EG 等）。
                .withDecimalStyle(java.time.format.DecimalStyle.of(locale))
                .withZone(zone.toZoneId())
        }

    /** 按时区 ID 取 [TimeZone]：JDK 静态工厂在主体内封装，单测经本入口取显式时区，不直引平台静态方法。 */
    internal fun zoneOf(id: String): TimeZone = TimeZone.getTimeZone(id)

    /**
     * 时间戳 → 页眉 `{时间}` 文本（纯 JVM 纯函数，离线可单测）。
     *
     * @param nowMs 时间戳（毫秒）。
     * @param pattern 格式串；缺省 [DEFAULT_TIME_PATTERN]（与旧 `HH:mm` 口径逐字一致）。
     * @param locale 显式区域；缺省 [Locale.getDefault()]（与旧实现同口径；测试须显式传入，不依赖默认）。
     * @param zone 显式时区；缺省 [TimeZone.getDefault()]（与旧实现同口径；测试须显式传入，不依赖默认）。
     */
    fun formatTime(
        nowMs: Long,
        pattern: String = DEFAULT_TIME_PATTERN,
        locale: Locale = Locale.getDefault(),
        zone: TimeZone = TimeZone.getDefault(),
    ): String = cachedFormatter(pattern, locale, zone).format(java.time.Instant.ofEpochMilli(nowMs))

    /**
     * 文本槽 `{电量}` 默认视觉口径：现状 `72%`（[BatteryTextFormat.PLAIN_PERCENT]）。
     *
     * 与 [defaultBatteryIconNumberFormat] 一起构成单一切换位：改一个常量即可在
     * A（现状：文本 `72%` / 图标裸 `72`）/ B（全裸数字）/ C（全带 `%`）三套口径间改档，
     * 无需改装配层；默认值与既有观感逐字一致。
     */
    val defaultBatteryTextSlotFormat: BatteryTextFormat = BatteryTextFormat.PLAIN_PERCENT

    /** 图标槽壳内数字默认视觉口径：现状裸数字 `72`（[BatteryTextFormat.BARE_NUMBER]）。 */
    val defaultBatteryIconNumberFormat: BatteryTextFormat = BatteryTextFormat.BARE_NUMBER

    /**
     * 电量百分比 → 单槽上屏文本（纯 JVM 纯函数，可离线单测）。
     *
     * 口径：
     *  - `percent < 0`：不可达哨兵（-1 及负数），返回空串，不上屏假值；
     *  - 正值先夹取到 0..100，越界按夹取值渲染；
     *  - 输出形态由 [format] 决定；读屏描述不走本函数（口径独立，见 [BatteryTextFormat]）。
     */
    fun batteryPercentText(percent: Int, format: BatteryTextFormat): String {
        if (percent < 0) return ""
        val clamped = percent.coerceIn(0, 100)
        return when (format) {
            BatteryTextFormat.PLAIN_PERCENT -> "$clamped%"
            BatteryTextFormat.BARE_NUMBER -> clamped.toString()
            BatteryTextFormat.PREFIXED -> "电量 $clamped%"
        }
    }

    /**
     * 从当前阅读态构占位符真值。
     *
     * @param nowMs 时间戳（毫秒）；页眉 `{时间}` 用。
     * @param batteryPercent 电量百分比 0..100；`-1` 表示不可用（`{电量}` 落空串，不上屏假值），
     *   其余越界值在占位符渲染侧夹取到 0..100。
     * @param remainLabel 剩余时长标签（`{剩余时长}` 用）；缺省空串，空态不上屏。
     */
    fun of(nowMs: Long, batteryPercent: Int, remainLabel: String = ""): ReaderInfoValues {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val totalPages = chapter?.pageSize ?: 0
        val current0 = ReadBook.durPageIndex
        val page1 = InkPageProgressCore.pageNumber1(current0, totalPages)
        val percent = InkPageProgressCore.percent(current0, totalPages)
        val chapterOrder = ReadBook.durChapterIndex + 1
        return ReaderInfoValues(
            bookName = book?.name.orEmpty(),
            chapterTitle = chapter?.title.orEmpty(),
            time = formatTime(nowMs),
            battery = batteryPercent,
            page = if (page1 > 0) page1.toString() else "",
            totalPages = when {
                totalPages <= 0 -> ""
                chapter?.isCompleted == true -> totalPages.toString()
                else -> "~$totalPages"
            },
            readProgress = InkChromeCore.progressLabel(percent),
            chapter = if (chapter != null) chapterOrder.toString() else "",
            // W98：章节总数未知（0）或为 1（单章书）时落空串，渲染层整段省略章节位置段。
            totalChapters = if (ReadBook.chapterSize > 1) ReadBook.chapterSize.toString() else "",
            remain = remainLabel,
        )
    }

    /** 六槽绑定：`ReadTipConfig` 类型编号 + 自定义模板，顺序同 `InkChromeSix.slots`。 */
    fun bindings(): List<ChromeBinding> = InkChromeSix.bindingsOf(
        headerLeft = ReadTipConfig.tipHeaderLeft,
        headerLeftTemplate = ReadTipConfig.tipHeaderLeftTemplate,
        headerMiddle = ReadTipConfig.tipHeaderMiddle,
        headerMiddleTemplate = ReadTipConfig.tipHeaderMiddleTemplate,
        headerRight = ReadTipConfig.tipHeaderRight,
        headerRightTemplate = ReadTipConfig.tipHeaderRightTemplate,
        footerLeft = ReadTipConfig.tipFooterLeft,
        footerLeftTemplate = ReadTipConfig.tipFooterLeftTemplate,
        footerMiddle = ReadTipConfig.tipFooterMiddle,
        footerMiddleTemplate = ReadTipConfig.tipFooterMiddleTemplate,
        footerRight = ReadTipConfig.tipFooterRight,
        footerRightTemplate = ReadTipConfig.tipFooterRightTemplate,
    )

    /**
     * 六槽上屏快照：配置 + 阅读态 + 时钟 + 电量一次装配。
     *
     * 页眉「状态栏显示时隐藏」模式下，状态栏可见性取 `!ReadBookConfig.hideStatusBar`
     * （与旧壳 `PageView.upStatusBar` 的 `isGone = ReadBookConfig.hideStatusBar` 同口径；
     * 多窗口分支在壳层，本件不判）。
     *
     * @param remainLabel 剩余时长标签（`{剩余时长}` 用）；缺省空串，空态不上屏。
     * @param headerMode 页眉模式；缺省现读 `ReadTipConfig.headerMode`（H12 由快照传入，避免静态散读）。
     * @param footerMode 页脚模式；缺省现读 `ReadTipConfig.footerMode`。
     * @param slotBindings 六槽绑定；缺省现读 `ReadTipConfig` 六槽（H12 由快照 `toBindings()` 传入）。
     */
    fun slots(
        nowMs: Long,
        batteryPercent: Int,
        remainLabel: String = "",
        headerMode: Int = ReadTipConfig.headerMode,
        footerMode: Int = ReadTipConfig.footerMode,
        slotBindings: List<ChromeBinding> = bindings(),
        statusBarVisible: Boolean = !ReadBookConfig.hideStatusBar,
    ): ChromeSlotTexts =
        InkChromeSix.assemble(
            bindings = slotBindings,
            values = of(nowMs, batteryPercent, remainLabel),
            headerMode = headerMode,
            footerMode = footerMode,
            statusBarVisible = statusBarVisible,
            chapterReady = chapterReady(),
        )

    /**
     * 章 / 页是否已就绪：总页 > 0 且当前页 1 基编号 > 0。
     *
     * 与 `InkChromeCore.assemble` 的 `chapterReady` 同口径（`totalPages > 0 && currentPage1 > 0`），
     * 只是取值来源换成当前阅读态；未就绪时页脚整行收空态，避免 `{阅读进度}` 出孤立 `0%`。
     */
    fun chapterReady(): Boolean {
        val totalPages = ReadBook.curTextChapter?.pageSize ?: 0
        if (totalPages <= 0) return false
        return InkPageProgressCore.pageNumber1(ReadBook.durPageIndex, totalPages) > 0
    }

    /**
     * 出厂预设 → 六槽绑定**唯一入口**（阶段三 W99，判据 X31）。
     *
     * 接线口径：
     *  - [preset] 缺省 [ChromePreset.STANDARD]，与今日 [bindings()] 默认口径逐字对齐：
     *    STANDARD 六槽 = 现状默认 chrome（页眉 书名 / 章节 / 时间，页脚 页码·总页数 / 进度 /
     *    剩余时长）；本函数不读 `ReadTipConfig`，用户配置接线属后续波次；
     *  - 六槽绑定仍走既有 [InkChromeSix.bindingsOf] 工厂（与 [bindings()] 同一装配入口），
     *    不另起 `listOf(ChromeBinding(...))` 第二套；预设模板作为自定义模板传入，旧类型编号
     *    置 0，模板选取 / 占位符替换 / 可见性门禁全部交回 `InkChromeSix` 既有链路；
     *  - 方案先经 [InkChromePreset.validate] 门禁：命中 [PresetValidation.Invalid] 任一问题
     *    （未知占位符 / 启用槽空模板 / 同槽重复占位符）即返回空绑定列表，不把半成品送上屏；
     *  - 本入口只到装配层：不写配置，不触 View / Context / ReadBook。
     *
     * @param preset 出厂预设；缺省 [ChromePreset.STANDARD]。
     * @return 六槽绑定，顺序同 [InkChromeSix.slots]（页眉左 / 中 / 右 → 页脚左 / 中 / 右）；
     *   方案校验不通过时返回空表。
     */
    fun bindingsForPreset(preset: ChromePreset = ChromePreset.STANDARD): List<ChromeBinding> =
        bindingsForPresetPlan(InkChromePreset.presetSlots(preset))

    /**
     * 预设方案 → 六槽绑定（internal：装配层复用；用户选预设落库属后续配置波次）。
     *
     * 门禁回落策略：校验为 [PresetValidation.Invalid] 时**返回空绑定列表**（不落 STANDARD）。
     * 未知占位符 / 空模板 / 同槽重复属于方案缺陷，回落到 STANDARD 会掩盖问题；空表交装配层
     * 按既有「全空绑定」口径处理（六槽落空串、两行不可见），与 `InkChromeSix` 空态一致。
     */
    internal fun bindingsForPresetPlan(plan: PresetSlotPlan): List<ChromeBinding> {
        if (InkChromePreset.validate(plan) is PresetValidation.Invalid) return emptyList()
        val templates = plan.templates()
        return InkChromeSix.bindingsOf(
            headerLeft = 0,
            headerLeftTemplate = templates[0],
            headerMiddle = 0,
            headerMiddleTemplate = templates[1],
            headerRight = 0,
            headerRightTemplate = templates[2],
            footerLeft = 0,
            footerLeftTemplate = templates[3],
            footerMiddle = 0,
            footerMiddleTemplate = templates[4],
            footerRight = 0,
            footerRightTemplate = templates[5],
        )
    }
}
