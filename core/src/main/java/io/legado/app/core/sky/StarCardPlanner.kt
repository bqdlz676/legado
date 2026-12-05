package io.legado.app.core.sky

import kotlin.math.ceil

/**
 * 星空天象层 · 星卡「三名字段 + 距离行 + 正文行」内容裁决契约（纯 JVM 内核；不联网、
 * 不读文件、不读时钟、不取随机、不持有 UI 类型、不拼中文展示句）。
 *
 * 分工：[StarCatalogIndex] 管分桶选层，`core/card/CardSizeNegotiator.kt` 管尺寸协商，
 * `core/sheet/SheetHeightSnapper.kt` 管版面切页；本件只裁决选中星开卡后出哪些字段行、
 * 各行显示与否、折叠几行、整卡落哪一档降级态，不回算坐标与星表装载。
 *
 * 规格回源：三名字段齐全有则显示、无距离不显示距离行（切片-26:156，规格:314，§七 判据
 * 第 4 条）；Sheet 截断 3 行 + 展开、星名 40 字不破版（切片-26:141，规格:299，§六 边界
 * 第 3 条）；星官 + 星座可切、默认星官（切片-26:14，规格:25）；距离其余不编
 * （切片-26:220，规格:125）；空字段不渲染对应行（切片-26:228，规格:133）；双体系分表
 * （切片-26:230，规格:135）。
 *
 * 边界：字段空白该行不出，缺键进 [StarCardResult.missingFields]，禁空串键值对；距离
 * null / 0 / 非有限整行不显示；正文折叠 3 行、展开不丢行；超长名只给折行档，不丢字、
 * 不溢出。纯函数：同输入两次求值逐序一致。
 */
interface StarCardPlannerContract {

    /** 视图模式：星官（默认）/ 星座；第三名字段来源随本档切换。切片-26:14（规格:25）。 */
    enum class ViewMode {
        /** 星官模式：第三名字段取星官 / 宿名。 */
        MANSION,

        /** 星座模式：第三名字段取星座名。 */
        CONSTELLATION,
    }

    /** 字号档：只影响折行每行可容字数与折叠容量；实际字宽由接线层度量端口校正。 */
    enum class FontSizeTier {
        /** 小字号：每行可容字数最少。 */
        SMALL,

        /** 中字号：默认档。 */
        MEDIUM,

        /** 大字号：每行可容字数最多。 */
        LARGE,
    }

    /** 名字段槽位：固定序 中文 → 西名 → 组别（宿 / 星官 / 星座），稳定序禁另抄副本。 */
    enum class NameSlot {
        /** 中文星名槽。 */
        CHINESE,

        /** 西名槽。 */
        WESTERN,

        /** 组别槽：星官名或星座名，来源随 [ViewMode] 切换。 */
        GROUP,
    }

    /** 折行档：超长名永远落到折行档之一，不溢出、不截断丢字。 */
    enum class NameWrapTier {
        /** 单行可容。 */
        SINGLE_LINE,

        /** 折两行。 */
        TWO_LINE,

        /** 折三行及以上；40 字以上长名落本档。 */
        MULTI_LINE,
    }

    /** 正文行类别键；行序固定 [MAGNITUDE] → [ALIAS]，禁另抄顺序副本。 */
    enum class BodyRowKey(val specKey: String) {
        /** 视星等行。 */
        MAGNITUDE("sky.card.body.magnitude"),

        /** 别名行（逐条一行）。 */
        ALIAS("sky.card.body.alias"),
    }

    /**
     * 整卡状态六档，互斥；多缺口并存取最严一档，全部缺口进 [StarCardResult.missingFields]。
     * 优先级：[EMPTY_DATA] > [MISSING_WESTERN] > [MISSING_GROUP] > [NO_DISTANCE] >
     * [LONG_NAME] > [COMPLETE]。
     */
    enum class SheetStatus {
        /** 完整：三名字段按当前模式齐全、距离有效、正文可裁决。 */
        COMPLETE,

        /** 缺西名降级：西名空白；西名行隐藏，缺键进缺失清单。 */
        MISSING_WESTERN,

        /** 缺组别降级：当前模式的星官名 / 星座名空白；组别行隐藏。 */
        MISSING_GROUP,

        /** 无距离精简：距离缺失 / 无效，距离行整行不显示。 */
        NO_DISTANCE,

        /** 超长名折行：任一可见名超阈值，按折行档排版，不丢字。 */
        LONG_NAME,

        /** 空数据兜底：三名字段全空，无可渲染星名；走程序化示意兜底口径。 */
        EMPTY_DATA,
    }

    /**
     * 名字段视图：槽位 + 显示与否 + 文案键 + 折行档 + 来源字段名。
     * @param visible false 时 [text] 恒为空串，不进展示键值对。
     * @param sourceField chineseName / westernName / mansionName / constellationName，
     *   供验收回源；另一模式字段不出现在本结论里。
     */
    data class NameView(
        val slot: NameSlot,
        val visible: Boolean,
        val key: String,
        val text: String,
        val wrap: NameWrapTier,
        val sourceField: String,
    )

    /** 距离行视图：无距离整行不显示；[visible] 为 false 时不出距离键值对。 */
    data class DistanceRow(
        val visible: Boolean,
        val key: String,
        val distanceLy: Double?,
    )

    /** 正文行：行序 + 类别键 + 文案键 + 折叠态；折叠只隐藏展示，不丢行。 */
    data class BodyRow(
        val order: Int,
        val key: BodyRowKey,
        val labelKey: String,
        val collapsed: Boolean,
    )

    /** 折叠裁决：折叠不丢行，全量正文行仍保留在 [StarCardResult.bodyRows]。 */
    data class FoldDecision(
        val expanded: Boolean,
        val capacity: Int,
        val visibleRowCount: Int,
        val overflowRowCount: Int,
        val expandable: Boolean,
    )

    /** 过滤留痕：被剔除 / 降级的输入逐条登记原因码 + 原值回显；不抛异常、不返 null。 */
    data class FilteredTrail(val code: String, val detail: String)

    /**
     * 裁决入参（上游解析后注入；本层不反推星表、不读时钟、不读文件）。
     * @param mode 默认星官；@param fontSizeTier null 按中字号兜底并留痕；
     * @param screenWidthPx ≤0 按长度兜底折行并留痕。
     */
    data class CardInput(
        val starId: String,
        val chineseName: String? = null,
        val westernName: String? = null,
        val mansionName: String? = null,
        val constellationName: String? = null,
        val magnitude: Double? = null,
        val distanceLy: Double? = null,
        val aliases: List<String> = emptyList(),
        val mode: ViewMode = ViewMode.MANSION,
        val expanded: Boolean = false,
        val fontSizeTier: FontSizeTier? = null,
        val screenWidthPx: Int = 0,
    )

    /** 裁决结论：三槽名字段 + 距离行 + 正文行 + 状态 + 缺失清单 + 留痕 + 折叠。 */
    data class StarCardResult(
        val starId: String,
        val status: SheetStatus,
        val mode: ViewMode,
        val names: List<NameView>,
        val distanceRow: DistanceRow,
        val bodyRows: List<BodyRow>,
        val fold: FoldDecision,
        val missingFields: List<String>,
        val trail: List<FilteredTrail>,
    )

    /** 判定规则与常量集中处：阈值 / 键名 / 容量单一来源，供单测逐例核对。 */
    object Contract {

        // 名字段文案键（稳定键，禁散落副本）。
        const val KEY_CHINESE: String = "sky.card.name.chinese"
        const val KEY_WESTERN: String = "sky.card.name.western"
        const val KEY_GROUP_MANSION: String = "sky.card.name.mansion"
        const val KEY_GROUP_CONSTELLATION: String = "sky.card.name.constellation"
        const val KEY_DISTANCE: String = "sky.card.distance"

        // 缺失字段键（missingFields 取值，单测逐字断言）。
        const val FIELD_CHINESE: String = "chineseName"
        const val FIELD_WESTERN: String = "westernName"
        const val FIELD_MANSION: String = "mansionName"
        const val FIELD_CONSTELLATION: String = "constellationName"
        const val FIELD_DISTANCE: String = "distanceLy"

        // 留痕原因码（trail 取值）。
        const val TRAIL_DISTANCE_INVALID: String = "DISTANCE_INVALID"
        const val TRAIL_ALIAS_BLANK: String = "ALIAS_BLANK"
        const val TRAIL_TIER_FALLBACK: String = "TIER_FALLBACK"
        const val TRAIL_WIDTH_INVALID: String = "WIDTH_INVALID"
        const val TRAIL_MAGNITUDE_INVALID: String = "MAGNITUDE_INVALID"

        /** 折叠态正文可容行数：切片-26:141（规格:299）「截断 3 行 + 展开」，3 行为规格原值。 */
        const val COLLAPSED_CAP_MEDIUM: Int = 3

        /** 小字号折叠容量：规格未给，兜底 2 行（字身更大则同屏行数更少）。 */
        const val COLLAPSED_CAP_SMALL: Int = 2

        /** 大字号折叠容量：规格未给，兜底 4 行（字身更小则同屏可容更多行）。 */
        const val COLLAPSED_CAP_LARGE: Int = 4

        /** 超长名阈值（字数）：切片-26:141（规格:299）「星名 40 字不破版」；>40 落 LONG_NAME。 */
        const val LONG_NAME_LIMIT: Int = 40

        /** 中字号每行基准可容字数兜底 10（规格未给字宽换算）。 */
        const val CHARS_PER_LINE_MEDIUM: Int = 10

        /** 小字号每行可容字数兜底 8。 */
        const val CHARS_PER_LINE_SMALL: Int = 8

        /** 大字号每行可容字数兜底 12。 */
        const val CHARS_PER_LINE_LARGE: Int = 12

        /** 基准屏宽（px）兜底 360：规格未给折行宽度基准，取常见窄屏。 */
        const val REF_WIDTH_PX: Int = 360

        /** 裁决入口：注入星记录与视图口径 → 三槽视图 + 距离行 + 正文行 + 状态 + 留痕。纯函数。 */
        fun plan(input: CardInput): StarCardResult {
            val trail = mutableListOf<FilteredTrail>()
            val tier = resolveTier(input.fontSizeTier, trail)
            val widthValid = input.screenWidthPx > 0
            if (!widthValid) {
                trail += FilteredTrail(TRAIL_WIDTH_INVALID, "屏宽 ${input.screenWidthPx} ≤0，折行按长度兜底")
            }

            val chinese = renderName(
                NameSlot.CHINESE, input.chineseName, KEY_CHINESE, FIELD_CHINESE,
                tier, input.screenWidthPx, widthValid,
            )
            val western = renderName(
                NameSlot.WESTERN, input.westernName, KEY_WESTERN, FIELD_WESTERN,
                tier, input.screenWidthPx, widthValid,
            )
            val groupSource = groupSourceForMode(input.mode, input)
            val group = renderName(
                NameSlot.GROUP, groupSource.raw, groupSource.key, groupSource.field,
                tier, input.screenWidthPx, widthValid,
            )
            val names = listOf(chinese, western, group)

            val distance = decideDistance(input.distanceLy, trail)

            val rawRows = buildRawRows(input, trail)
            val fold = decideFold(rawRows.size, input.expanded, tier)
            // order 为同类别内的局部序号：视星等行 0 起，别名行各自 0 起；折叠位仍按全局行序判定。
            var magnitudeSeq = 0
            var aliasSeq = 0
            val bodyRows = rawRows.mapIndexed { globalIndex, raw ->
                val order = if (raw.key == BodyRowKey.MAGNITUDE) magnitudeSeq++ else aliasSeq++
                BodyRow(
                    order = order,
                    key = raw.key,
                    labelKey = raw.labelKey,
                    collapsed = globalIndex >= fold.capacity && !fold.expanded,
                )
            }

            val missing = mutableListOf<String>()
            if (!chinese.visible) missing += FIELD_CHINESE
            if (!western.visible) missing += FIELD_WESTERN
            if (!group.visible) missing += groupSource.field
            if (!distance.visible) missing += FIELD_DISTANCE

            return StarCardResult(
                starId = input.starId,
                status = decideStatus(names, distance, missing),
                mode = input.mode,
                names = names,
                distanceRow = distance,
                bodyRows = bodyRows,
                fold = fold,
                missingFields = missing.distinct(),
                trail = trail.toList(),
            )
        }

        /** 字号档兜底：null 落中字号并留痕；枚举类型安全，无可越界枚举值。 */
        private fun resolveTier(raw: FontSizeTier?, trail: MutableList<FilteredTrail>): FontSizeTier =
            if (raw == null) {
                trail += FilteredTrail(TRAIL_TIER_FALLBACK, "字号档为空，兜底中字号")
                FontSizeTier.MEDIUM
            } else {
                raw
            }

        /** 按模式取组别字段；另一模式字段不进本结论，杜绝模式切换残留。 */
        private fun groupSourceForMode(mode: ViewMode, input: CardInput): GroupSource = when (mode) {
            ViewMode.MANSION -> GroupSource(input.mansionName, KEY_GROUP_MANSION, FIELD_MANSION)
            ViewMode.CONSTELLATION -> GroupSource(
                input.constellationName, KEY_GROUP_CONSTELLATION, FIELD_CONSTELLATION,
            )
        }

        /** 组装名字段视图：空白不可见；可见时按字号档与屏宽给折行档，名字不丢字。 */
        private fun renderName(
            slot: NameSlot,
            raw: String?,
            key: String,
            sourceField: String,
            tier: FontSizeTier,
            widthPx: Int,
            widthValid: Boolean,
        ): NameView {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) {
                return NameView(slot, false, key, "", NameWrapTier.SINGLE_LINE, sourceField)
            }
            return NameView(
                slot = slot,
                visible = true,
                key = key,
                text = trimmed,
                wrap = wrapTier(trimmed, tier, widthPx, widthValid),
                sourceField = sourceField,
            )
        }

        /** 折行档：按每行可容字数算行号；屏宽非法按长度兜底，长名恒落多行档。 */
        private fun wrapTier(
            name: String,
            tier: FontSizeTier,
            widthPx: Int,
            widthValid: Boolean,
        ): NameWrapTier {
            var perLine = when (tier) {
                FontSizeTier.SMALL -> CHARS_PER_LINE_SMALL
                FontSizeTier.MEDIUM -> CHARS_PER_LINE_MEDIUM
                FontSizeTier.LARGE -> CHARS_PER_LINE_LARGE
            }
            if (widthValid && widthPx < REF_WIDTH_PX) {
                perLine = (perLine * widthPx / REF_WIDTH_PX).coerceAtLeast(1)
            }
            val lines = ceil(name.length.toDouble() / perLine).toInt()
            return when {
                lines <= 1 -> NameWrapTier.SINGLE_LINE
                lines == 2 -> NameWrapTier.TWO_LINE
                else -> NameWrapTier.MULTI_LINE
            }
        }

        /** 距离行裁决：非 null、有限且 >0 才显示；其余隐藏并按原因留痕。 */
        private fun decideDistance(
            distanceLy: Double?,
            trail: MutableList<FilteredTrail>,
        ): DistanceRow {
            if (distanceLy == null) {
                return DistanceRow(false, KEY_DISTANCE, null)
            }
            if (!distanceLy.isFinite() || distanceLy <= 0.0) {
                trail += FilteredTrail(
                    TRAIL_DISTANCE_INVALID,
                    "距离 $distanceLy 非有效距离（须有限且 >0），距离行不显示",
                )
                return DistanceRow(false, KEY_DISTANCE, null)
            }
            return DistanceRow(true, KEY_DISTANCE, distanceLy)
        }

        /** 正文行原始三元组：视星等行 → 别名行；空白 / 非有限不入行，别名空白过滤留痕。 */
        private data class RawRow(val key: BodyRowKey, val labelKey: String)

        private fun buildRawRows(input: CardInput, trail: MutableList<FilteredTrail>): List<RawRow> {
            val rows = mutableListOf<RawRow>()
            val mag = input.magnitude
            if (mag != null) {
                if (!mag.isFinite()) {
                    trail += FilteredTrail(TRAIL_MAGNITUDE_INVALID, "视星等 $mag 非有限，不进正文")
                } else {
                    rows += RawRow(BodyRowKey.MAGNITUDE, BodyRowKey.MAGNITUDE.specKey)
                }
            }
            input.aliases.forEachIndexed { index, alias ->
                val trimmed = alias.trim()
                if (trimmed.isEmpty()) {
                    trail += FilteredTrail(TRAIL_ALIAS_BLANK, "第 $index 个别名为空，已过滤")
                } else {
                    rows += RawRow(BodyRowKey.ALIAS, "${BodyRowKey.ALIAS.specKey}.$index")
                }
            }
            return rows.toList()
        }

        /** 折叠裁决：展开态全可见；折叠态超容量部分标记折叠，行数不丢。 */
        private fun decideFold(rowCount: Int, expanded: Boolean, tier: FontSizeTier): FoldDecision {
            val capacity = when (tier) {
                FontSizeTier.SMALL -> COLLAPSED_CAP_SMALL
                FontSizeTier.MEDIUM -> COLLAPSED_CAP_MEDIUM
                FontSizeTier.LARGE -> COLLAPSED_CAP_LARGE
            }
            val overflow = (rowCount - capacity).coerceAtLeast(0)
            val visible = if (expanded) rowCount else capacity.coerceAtMost(rowCount)
            return FoldDecision(expanded, capacity, visible, overflow, overflow > 0)
        }

        /** 状态裁决：按优先级取最严一档；超长名与无距离不挤掉缺字段降级。 */
        private fun decideStatus(
            names: List<NameView>,
            distance: DistanceRow,
            missing: List<String>,
        ): SheetStatus {
            val anyNameVisible = names.any { it.visible }
            val hasLongName = names.any { it.visible && it.text.length > LONG_NAME_LIMIT }
            return when {
                !anyNameVisible -> SheetStatus.EMPTY_DATA
                missing.contains(FIELD_WESTERN) -> SheetStatus.MISSING_WESTERN
                missing.contains(FIELD_MANSION) || missing.contains(FIELD_CONSTELLATION) ->
                    SheetStatus.MISSING_GROUP
                !distance.visible -> SheetStatus.NO_DISTANCE
                hasLongName -> SheetStatus.LONG_NAME
                else -> SheetStatus.COMPLETE
            }
        }

        /** 组别来源三元组：原始值 + 文案键 + 缺失字段键。 */
        private data class GroupSource(val raw: String?, val key: String, val field: String)
    }
}

/**
 * 星卡内容裁决纯函数门面：规则收口在 [StarCardPlannerContract.Contract]，
 * 本对象只做门面转发。〔写法口径〕object 内一律用全限定名引用嵌套类型。
 */
object StarCardPlanner : StarCardPlannerContract {

    /** 裁决门面：委托 [StarCardPlannerContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(input: StarCardPlannerContract.CardInput): StarCardPlannerContract.StarCardResult =
        StarCardPlannerContract.Contract.plan(input)
}
