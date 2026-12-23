package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate

/**
 * 出厂页眉页脚预设（阶段三 W96，判据 X25）。
 *
 * 本件只出**模板串与占位符集合**：三套「一键选择」在六槽上的固定模板方案，
 * 不含渲染、不接线、不读配置、不触 View / Context / ReadBook。渲染仍交既有
 * `InkChromeSix`（模板选取 → 占位符真替换 → 可见性门禁），本波不改 `InkChromeSix`、
 * 不改任何 config 文件。
 *
 * 三套口径：
 *  - [ChromePreset.MINIMAL] 极简：页眉中 `{章节}`，页脚中 `{阅读进度}`；
 *  - [ChromePreset.STANDARD] 标准（现状默认）：页眉 `{书名} | {章节} | {时间}`，
 *    页脚 `{页码}/{总页数} | {阅读进度} | {剩余时长}`；
 *  - [ChromePreset.FULL] 信息全：标准之上，页眉左 `{书名}·{章节序号}/{章节总数}`，
 *    页脚中 `{阅读进度}（{章节序号}/{章节总数}）`。
 *
 * 槽位顺序与 `InkChromeSix.slots` 对齐：页眉左 / 中 / 右 → 页脚左 / 中 / 右。
 */
enum class ChromePreset {
    /** 极简：最快进入阅读、屏占比最高，只留章节名与阅读进度。 */
    MINIMAL,

    /** 标准：现状默认口径，书名 / 章节 / 时间 + 页码 / 进度 / 剩余时长。 */
    STANDARD,

    /** 信息全：标准之上补章节序号 / 章节总数，页眉左与页脚中各带一份章序位置。 */
    FULL,
}

/**
 * 单槽方案：模板串 + 是否启用。
 *
 * @property template 槽位模板串（启用槽为非空模板；关闭槽恒为空串，不上屏）。
 * @property enabled 该槽是否启用；关闭槽不参与渲染与占位符统计。
 */
data class PresetSlot(
    val template: String,
    val enabled: Boolean,
)

/**
 * 六槽模板方案（纯数据，不含渲染结果）。
 *
 * 槽位归属：[headerLeft] / [headerMiddle] / [headerRight] 为页眉三槽，
 * [footerLeft] / [footerMiddle] / [footerRight] 为页脚三槽。
 */
data class PresetSlotPlan(
    val headerLeft: PresetSlot,
    val headerMiddle: PresetSlot,
    val headerRight: PresetSlot,
    val footerLeft: PresetSlot,
    val footerMiddle: PresetSlot,
    val footerRight: PresetSlot,
) {

    /** 六槽按页眉左 / 中 / 右 → 页脚左 / 中 / 右顺序排列。 */
    fun slots(): List<PresetSlot> = listOf(
        headerLeft, headerMiddle, headerRight,
        footerLeft, footerMiddle, footerRight,
    )

    /** 六槽模板串，顺序同 [slots]。 */
    fun templates(): List<String> = slots().map { it.template }
}

/**
 * 预设方案校验结论（错误型枚举，**不抛异常**）。设计约束不满足时返回 [Invalid]，
 * 由调用方裁决；纯函数路径上不出现运行时异常分支。
 */
sealed interface PresetValidation {

    /** 方案通过：占位符全部在 12 个之内、无空模板槽、无同槽重复占位符。 */
    object Valid : PresetValidation

    /** 方案不通过：命中的问题清单（同一槽可同时命中多条）。 */
    data class Invalid(val issues: List<PresetIssue>) : PresetValidation
}

/** 预设校验命中的问题类别。 */
enum class PresetIssue {
    /** 模板串里出现了 12 个在册占位符之外的未知标记（如 `{电量百分比}`）。 */
    UNKNOWN_PLACEHOLDER,

    /** 启用槽给了空白模板（null / 空串 / 纯空白），空槽不上屏。 */
    EMPTY_TEMPLATE,

    /** 同一条槽模板内同一占位符出现 ≥2 次（如 `{章节}/{章节}`）。 */
    DUPLICATE_PLACEHOLDER,
}

/**
 * 出厂预设纯函数：模板方案 / 占位符集合 / 模板列表 / 方案校验。
 *
 * 可见性 `internal`：仅模块内装配层引用；预设与配置的接线（类型编号 / 自定义模板
 * 回落、用户选预设落库）属后续波次，本件不提供配置入口。
 */
internal object InkChromePreset {

    /** 关闭槽：恒空串、不启用，不占上屏内容。 */
    private val OFF = PresetSlot("", enabled = false)

    /**
     * 取某套预设的六槽模板方案。
     */
    fun presetSlots(preset: ChromePreset): PresetSlotPlan = when (preset) {
        ChromePreset.MINIMAL -> PresetSlotPlan(
            headerLeft = OFF,
            headerMiddle = PresetSlot(ReaderInfoTemplate.CHAPTER_TITLE, enabled = true),
            headerRight = OFF,
            footerLeft = OFF,
            footerMiddle = PresetSlot(ReaderInfoTemplate.READ_PROGRESS, enabled = true),
            footerRight = OFF,
        )

        ChromePreset.STANDARD -> PresetSlotPlan(
            headerLeft = PresetSlot(ReaderInfoTemplate.BOOK_NAME, enabled = true),
            headerMiddle = PresetSlot(ReaderInfoTemplate.CHAPTER_TITLE, enabled = true),
            headerRight = PresetSlot(ReaderInfoTemplate.TIME, enabled = true),
            footerLeft = PresetSlot(
                "${ReaderInfoTemplate.PAGE}/${ReaderInfoTemplate.TOTAL_PAGES}",
                enabled = true,
            ),
            footerMiddle = PresetSlot(ReaderInfoTemplate.READ_PROGRESS, enabled = true),
            footerRight = PresetSlot(ReaderInfoTemplate.REMAIN, enabled = true),
        )

        ChromePreset.FULL -> PresetSlotPlan(
            headerLeft = PresetSlot(
                "${ReaderInfoTemplate.BOOK_NAME}·" +
                    "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}",
                enabled = true,
            ),
            headerMiddle = PresetSlot(ReaderInfoTemplate.CHAPTER_TITLE, enabled = true),
            headerRight = PresetSlot(ReaderInfoTemplate.TIME, enabled = true),
            footerLeft = PresetSlot(
                "${ReaderInfoTemplate.PAGE}/${ReaderInfoTemplate.TOTAL_PAGES}",
                enabled = true,
            ),
            footerMiddle = PresetSlot(
                "${ReaderInfoTemplate.READ_PROGRESS}（" +
                    "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}）",
                enabled = true,
            ),
            footerRight = PresetSlot(ReaderInfoTemplate.REMAIN, enabled = true),
        )
    }

    /**
     * 这套预设在 12 个在册占位符里实际用到的集合（去重，跨槽复用只计一次）。
     */
    fun presetExtraPlaceholders(preset: ChromePreset): Set<String> =
        placeholdersOf(presetSlots(preset))

    /**
     * 六槽模板串列表，顺序：页眉左 / 中 / 右 → 页脚左 / 中 / 右（与 `InkChromeSix.slots` 对齐）。
     */
    fun presetToTemplates(preset: ChromePreset): List<String> =
        presetSlots(preset).templates()

    /**
     * 方案校验：逐槽查未知占位符 / 空模板 / 同槽重复占位符。
     *
     * 门禁口径：
     *  - 关闭槽（[PresetSlot.enabled] = false）模板恒空，不参与三项检查；
     *  - 启用槽模板为空白 → [PresetIssue.EMPTY_TEMPLATE]；
     *  - 模板内每个 `{...}` 标记不在 [ReaderInfoTemplate.placeholders] 内 →
     *    [PresetIssue.UNKNOWN_PLACEHOLDER]；
     *  - 同一条槽模板内同一占位符出现 ≥2 次 → [PresetIssue.DUPLICATE_PLACEHOLDER]。
     *
     * 跨槽复用同一占位符（FULL 页眉左与页脚中都含章节序号 / 章节总数）不在此门禁内：
     * 渲染按槽独立进行，跨槽复用与 `InkChromeSix` 既有逐槽渲染口径一致。
     *
     * @return [PresetValidation.Valid] 或 [PresetValidation.Invalid]（问题清单）；不抛异常。
     */
    fun validate(plan: PresetSlotPlan): PresetValidation {
        val issues = mutableListOf<PresetIssue>()
        plan.slots().forEach { slot ->
            if (!slot.enabled) return@forEach
            if (slot.template.isBlank()) {
                issues.add(PresetIssue.EMPTY_TEMPLATE)
            }
            val tokens = extractTokens(slot.template)
            tokens.forEach { token ->
                if (token !in ReaderInfoTemplate.placeholders) {
                    issues.add(PresetIssue.UNKNOWN_PLACEHOLDER)
                }
            }
            val repeated = tokens.groupBy { it }.any { (_group, values) -> values.size >= 2 }
            if (repeated) {
                issues.add(PresetIssue.DUPLICATE_PLACEHOLDER)
            }
        }
        return if (issues.isEmpty()) {
            PresetValidation.Valid
        } else {
            PresetValidation.Invalid(issues)
        }
    }

    /** 取一套方案在六槽模板里出现过的全部占位符（去重）。 */
    fun placeholdersOf(plan: PresetSlotPlan): Set<String> =
        plan.templates().flatMap { extractTokens(it) }.toSet()

    /**
     * 从模板串抽取 `{...}` 占位符标记（保留原串，不做替换）。
     * 嵌套 / 邻接花括号按 `ReaderInfoTemplate.parse` 既有口径不展开，此处只做表层提取。
     */
    internal fun extractTokens(template: String): List<String> =
        TOKEN_REGEX.findAll(template).map { it.value }.toList()

    /** 占位符标记正则：花括号内不含花括号，匹配 `{书名}` 形态。 */
    private val TOKEN_REGEX = Regex("\\{[^{}]*\\}")
}
