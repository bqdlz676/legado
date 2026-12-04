package io.legado.app.core.campaign

import io.legado.app.core.campaign.BattleReportComposerContract.ComposerResult
import io.legado.app.core.campaign.BattleReportComposerContract.ReportRequest
import io.legado.app.core.campaign.BattleReportComposerContract.ReportSlot
/**
 * 战役沙盘 · 战报文案模板装配内核（纯 JVM，功能侧冻结项）。
 *
 * 〔职责边界·冻结〕W38 [BattleOutcomeSummaryContract] 收口「战果四态 + 偏差分级」；本内核只做
 * 下游装配：把结论槽位（胜方 / 败方 / 对阵双方 / 伤亡 / 城池 / 历时 / 史实偏差提示）填进内置
 * 文言模板，按偏差等级切换措辞，缺位槽位给占位措辞而非留空。战报卡排版、配色、动画归上层与
 * 视觉侧，core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔装配顺序·写死〕模板登记 → 槽位类型校验 → 空战果闸门 → 胜负未知闸门 → 标识矛盾闸门 →
 * 偏差等级闸门 → 缺位占位收集 → 行文装配 → 超长截断；先命中先返回，不抽签、不按输入顺序投票。
 *
 * 〔边界口径·冻结〕模板未登记 / 类型不符 / 胜方缺位 / 胜败同体 / 等级缺位 → Rejected；
 * 全无条目 → InsufficientData；可选槽位缺位 → PartialComposed（占位入文，missing 列明）；
 * 不抛异常、不猜阵营、不用默认「与史实吻合」兜底。
 */
interface BattleReportComposerContract {

    /** 槽位种类封闭标记：STRING 单句文言，STRING_LIST 多条目顿号串联。 */
    enum class SlotKind { STRING, STRING_LIST }

    /**
     * 战报槽位封闭枚举；声明顺序即行文顺序（槽位顺序稳定闸），单测逐位核对。
     * @property slotKey 槽位标识（raw 槽位表键）；[label] 中文短句供缺槽理由回源
     * @property kind 期望运行时类型；类型不符落 Rejected，不静默强转
     */
    enum class ReportSlot(val slotKey: String, val label: String, val kind: SlotKind) {
        /** 胜方：单句，缺位 / 空白落胜负未知拒绝，不进占位分支。 */
        WINNER("winner", "胜方", SlotKind.STRING),
        /** 败方：单句，缺位给「败方未详」占位，不阻断装配。 */
        LOSER("loser", "败方", SlotKind.STRING),
        /** 对阵双方：多条目，缺位给「对阵双方未详」占位。 */
        SIDES("sides", "对阵双方", SlotKind.STRING_LIST),
        /** 伤亡条目：多条目，缺位给「伤亡明细未详」占位。 */
        CASUALTIES("casualties", "伤亡条目", SlotKind.STRING_LIST),
        /** 城池条目：多条目，缺位给「城池易手未详」占位。 */
        CITIES("cities", "城池条目", SlotKind.STRING_LIST),
        /** 历时：单句，缺位给「历时未详」占位。 */
        DURATION("duration", "历时", SlotKind.STRING),
        /** 史实偏差提示：单句，由偏差等级措辞 + 偏差条目描述拼接。 */
        DEVIATION_NOTE("deviationNote", "史实偏差提示", SlotKind.STRING),
    }

    /**
     * 装配请求：不可变纯数据；可选槽位以 null / 空表表示缺位，不补默认值。
     * 〔字段口径〕[winnerSideId] 仅作矛盾比对不进文案；[winnerName] 空白落胜负未知；
     * [loserSideId] 与胜方同体落矛盾拒绝；[deviationLevel] 缺位落等级未知拒绝。
     */
    data class ReportRequest(
        val templateId: String,
        val winnerSideId: String?,
        val winnerName: String?,
        val loserSideId: String?,
        val loserName: String?,
        val sideNames: List<String>,
        val casualtyLines: List<String>,
        val cityLines: List<String>,
        val durationText: String?,
        val deviationLevel: BattleOutcomeSummaryContract.DeviationLevel?,
        val deviationNotes: List<String>,
    )

    /** 装配结果四态封闭：装配完成 / 部分装配（占位）/ 硬拒绝 / 数据不足，互斥，禁 null 兜底。 */
    sealed interface ComposerResult {

        /** 装配完成：[text] 成稿；[slots] 槽位 → 成稿取值，键序与 [ReportSlot] 声明序一致。 */
        data class Composed(val text: String, val slots: Map<ReportSlot, String>) : ComposerResult

        /** 部分装配：可选槽位缺位已用占位措辞入文；[missing] 列明缺位槽位，[reason] 说明口径。 */
        data class PartialComposed(val text: String, val missing: List<ReportSlot>, val reason: String) : ComposerResult

        /** 硬拒绝：模板缺失 / 类型不符 / 胜负未知 / 标识矛盾 / 等级未知；[reason] 中文短句。 */
        data class Rejected(val reason: String) : ComposerResult

        /** 数据不足：全无条目可装配；[reason] 说明口径，不得解释为「战报如常」。 */
        data class InsufficientData(val reason: String) : ComposerResult
    }

    /** 装配规则口径（纯函数，阈值与模板常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 默认内置模板标识；文言简式，供上层不传模板时选用。 */
        const val DEFAULT_TEMPLATE_ID: String = "wenyan-brief"

        /**
         * 成稿字数上限：超过即截断并附省略号。取值口径：一屏战报卡可容篇幅；
         * 切片未给硬性字数，B 段对照 UI 卡面复核。
         */
        const val MAX_REPORT_CHARS: Int = 240

        // 占位措辞常量：缺位槽位一律给可读文言短句，禁留空括号 / 空白。
        private const val PLACEHOLDER_WINNER = "胜方未详"
        private const val PLACEHOLDER_LOSER = "败方未详"
        private const val PLACEHOLDER_SIDES = "对阵双方未详"
        private const val PLACEHOLDER_CASUALTIES = "伤亡明细未详"
        private const val PLACEHOLDER_CITIES = "城池易手未详"
        private const val PLACEHOLDER_DURATION = "历时未详"
        private const val PLACEHOLDER_DEVIATION = "史事记载未详"

        /** 内置模板登记项：标题 + 行文槽位序；模板文案内置于此，不引外部文件。 */
        private data class BuiltinTemplate(val id: String, val title: String, val slots: List<ReportSlot>)

        /** 内置模板登记表：未登记标识落模板缺失拒绝，不猜最近模板。 */
        private val TEMPLATES: Map<String, BuiltinTemplate> = listOf(
            BuiltinTemplate(DEFAULT_TEMPLATE_ID, "战报", ReportSlot.entries.toList()),
        ).associateBy { it.id }

        /** 装配入口：类型化请求 → raw 槽位表 → [composeRaw]。纯函数，不读时钟 / 平台状态。 */
        fun compose(request: ReportRequest): ComposerResult {
            // 标识矛盾闸门：胜方与败方同体，先于占位装配拒绝。
            val winnerId = request.winnerSideId?.trim().orEmpty()
            val loserId = request.loserSideId?.trim().orEmpty()
            if (winnerId.isNotEmpty() && loserId.isNotEmpty() && winnerId == loserId) {
                return ComposerResult.Rejected(
                    "双胜矛盾：胜方与败方标识同为「$winnerId」，战果口径自相矛盾",
                )
            }
            // 偏差等级闸门：等级缺位无法选择措辞，显式拒绝，不按「吻合」兜底。
            if (request.deviationLevel == null) {
                return ComposerResult.Rejected(
                    "偏差等级未知：未给史实偏差等级，无法选择战报偏差措辞",
                )
            }
            val slots: Map<ReportSlot, Any?> = mapOf(
                ReportSlot.WINNER to request.winnerName?.trim(),
                ReportSlot.LOSER to request.loserName?.trim(),
                ReportSlot.SIDES to request.sideNames.map { it.trim() },
                ReportSlot.CASUALTIES to request.casualtyLines.map { it.trim() },
                ReportSlot.CITIES to request.cityLines.map { it.trim() },
                ReportSlot.DURATION to request.durationText?.trim(),
                ReportSlot.DEVIATION_NOTE to composeDeviationNote(request.deviationLevel, request.deviationNotes),
            )
            return composeRaw(request.templateId.trim(), slots)
        }

        /** raw 装配入口：显式槽位表（键 → 取值）；模板 / 类型 / 空位 / 成败 / 等级闸门在此闭合。 */
        fun composeRaw(templateId: String, slots: Map<ReportSlot, Any?>): ComposerResult {
            // 闸门①：模板缺失。未登记标识不猜最近模板，落硬拒绝。
            val template = TEMPLATES[templateId]
                ?: return ComposerResult.Rejected(
                    "模板缺失：模板标识「$templateId」未登记于内置模板表",
                )
            // 闸门②：槽位类型不符。逐槽核对期望种类；null 视为缺位，不判类型错误。
            for (slot in ReportSlot.entries) {
                val value = slots[slot] ?: continue
                describeTypeMismatch(slot, value)?.let { return ComposerResult.Rejected(it) }
            }
            // 闸门③：空战果。胜方、双方、伤亡、城池、历时诸槽皆无条目，无可装配成稿。
            val winner = slots[ReportSlot.WINNER] as? String
            val sides = slots[ReportSlot.SIDES] as? List<*>
            val casualties = slots[ReportSlot.CASUALTIES] as? List<*>
            val cities = slots[ReportSlot.CITIES] as? List<*>
            val duration = slots[ReportSlot.DURATION] as? String
            if (winner.isNullOrBlank() && sides.isNullOrEmpty() && casualties.isNullOrEmpty() &&
                cities.isNullOrEmpty() && duration.isNullOrBlank()
            ) {
                return ComposerResult.InsufficientData(
                    "战果为空：胜方、对阵、伤亡、城池、历时诸槽皆无条目，无可装配战报",
                )
            }
            // 闸门④：胜负未知。胜方缺位 / 空白不占位成文，落硬拒绝。
            if (winner.isNullOrBlank()) {
                return ComposerResult.Rejected("胜负未知：胜方槽位缺位或为空白，无法裁定战报主辞")
            }
            // 缺位收集：可选槽位空白入 missing，成稿以占位措辞替代；胜方不在此列。
            val missing = mutableListOf<ReportSlot>()
            val filled = mutableMapOf<ReportSlot, String>()
            for (slot in template.slots) {
                val text = slotToText(slot, slots[slot])
                if (text == null) {
                    missing += slot
                    filled[slot] = placeholderFor(slot)
                } else {
                    filled[slot] = text
                }
            }
            val text = truncate(assemble(template.title, filled))
            return if (missing.isEmpty()) {
                ComposerResult.Composed(text, filled)
            } else {
                ComposerResult.PartialComposed(
                    text = text,
                    missing = missing.toList(),
                    reason = "部分槽位缺位，已以占位措辞装配：" + missing.joinToString("、") { it.label },
                )
            }
        }

        /**
         * W38 战果四态 → 战报结果四态映射；只读复用 W38 公开字段，不回写其结论。
         * Summarized 走类型化装配；Partial 随附已得摘要直落部分装配；Contradicted /
         * InsufficientData 按原理由平移。
         */
        fun composeOutcome(
            result: BattleOutcomeSummaryContract.BattleOutcomeResult,
            templateId: String = DEFAULT_TEMPLATE_ID,
        ): ComposerResult = when (result) {
            is BattleOutcomeSummaryContract.BattleOutcomeResult.Summarized ->
                compose(buildRequest(result.summary, result.deviations, templateId))

            is BattleOutcomeSummaryContract.BattleOutcomeResult.Partial -> {
                val summary = result.summary
                ComposerResult.PartialComposed(
                    text = truncate("【战报】${assemblePartialSummary(summary)}"),
                    missing = ReportSlot.entries.filter { slot -> isPartialSlotAbsent(slot, summary) },
                    reason = result.reason,
                )
            }

            is BattleOutcomeSummaryContract.BattleOutcomeResult.Contradicted ->
                ComposerResult.Rejected(result.reasons.joinToString("；"))

            is BattleOutcomeSummaryContract.BattleOutcomeResult.InsufficientData ->
                ComposerResult.InsufficientData(result.reason)
        }

        /** 类型不符描述：返回中文理由即拒绝；null = 类型相符。 */
        private fun describeTypeMismatch(slot: ReportSlot, value: Any): String? = when (slot.kind) {
            SlotKind.STRING -> if (value is String) null
            else "槽位类型不符：槽位「${slot.label}」期望单句文本，实得 ${typeName(value)}"

            SlotKind.STRING_LIST -> when {
                value !is List<*> ->
                    "槽位类型不符：槽位「${slot.label}」期望多条目表，实得 ${typeName(value)}"
                value.any { it !is String } ->
                    "槽位类型不符：槽位「${slot.label}」条目须为文本，实得混型表"
                else -> null
            }
        }

        /** 取值种类短名：不引反射，按实参种类给中文回源。 */
        private fun typeName(value: Any): String = when (value) {
            is String -> "文本"
            is List<*> -> "条目表"
            else -> "未知类型"
        }

        /** 槽位取值 → 成稿文本；空白 / 空表返回 null 走占位分支。 */
        private fun slotToText(slot: ReportSlot, value: Any?): String? {
            if (value == null) return null
            return when (slot.kind) {
                SlotKind.STRING -> (value as String).ifBlank { null }
                SlotKind.STRING_LIST -> {
                    val list = (value as List<*>).filterIsInstance<String>().map { it.trim() }.filter { it.isNotEmpty() }
                    if (list.isEmpty()) null else list.joinToString("、")
                }
            }
        }

        /** 缺位槽位占位措辞：与槽位一一对应，成稿不留空括号。 */
        private fun placeholderFor(slot: ReportSlot): String = when (slot) {
            ReportSlot.WINNER -> PLACEHOLDER_WINNER
            ReportSlot.LOSER -> PLACEHOLDER_LOSER
            ReportSlot.SIDES -> PLACEHOLDER_SIDES
            ReportSlot.CASUALTIES -> PLACEHOLDER_CASUALTIES
            ReportSlot.CITIES -> PLACEHOLDER_CITIES
            ReportSlot.DURATION -> PLACEHOLDER_DURATION
            ReportSlot.DEVIATION_NOTE -> PLACEHOLDER_DEVIATION
        }

        /** 行文装配：按模板槽位序拼文言成稿；各分句自带起首虚词，占位分句独立成句。 */
        private fun assemble(title: String, slots: Map<ReportSlot, String>): String {
            val winner = slots.getValue(ReportSlot.WINNER)
            val loser = slots.getValue(ReportSlot.LOSER)
            val sides = slots.getValue(ReportSlot.SIDES)
            val casualties = slots.getValue(ReportSlot.CASUALTIES)
            val cities = slots.getValue(ReportSlot.CITIES)
            val duration = slots.getValue(ReportSlot.DURATION)
            val deviation = slots.getValue(ReportSlot.DEVIATION_NOTE)
            return "【$title】${winner} 胜 ${loser}。对阵：$sides。$duration。" +
                "伤亡：$casualties。城池：$cities。$deviation"
        }

        /** 偏差等级措辞：四级封闭映射；等级未知在调用方闸门已拒，此处不出现 null 分支。 */
        private fun composeDeviationNote(
            level: BattleOutcomeSummaryContract.DeviationLevel,
            notes: List<String>,
        ): String {
            val head = when (level) {
                BattleOutcomeSummaryContract.DeviationLevel.MATCH -> "史事吻合：与史实记载悉相符节，无偏差条目。"
                BattleOutcomeSummaryContract.DeviationLevel.MINOR -> "史事微偏：细节与旧典小有出入。"
                BattleOutcomeSummaryContract.DeviationLevel.MODERATE -> "史事相左：数处条目与史实不合。"
                BattleOutcomeSummaryContract.DeviationLevel.SEVERE -> "史事大谬：终局大势与史实大相径庭。"
            }
            val detail = notes.map { it.trim() }.filter { it.isNotEmpty() }
            return if (detail.isEmpty()) head else head + detail.joinToString("；")
        }

        /** 超长截断：超上限取前 MAX-2 字并附双省略号；未超原样返回。 */
        private fun truncate(text: String): String {
            if (text.length <= MAX_REPORT_CHARS) return text
            return text.take(MAX_REPORT_CHARS - 2) + "……"
        }

        /** W38 摘要 → 类型化请求；可读名回退到标识，损耗 / 城池条目按标识确定性排序。 */
        private fun buildRequest(
            summary: BattleOutcomeSummaryContract.BattleSummary,
            deviations: List<BattleOutcomeSummaryContract.Deviation>,
            templateId: String,
        ): ReportRequest {
            val sideNames = summary.sideNames
            val casualtyLines = summary.sideLosses.entries.sortedBy { it.key }.map { (id, loss) ->
                "「${sideNames[id] ?: id}」损耗 ${formatLoss(loss)}"
            }
            val cityLines = summary.finalHoldings.entries.sortedBy { it.key }.map { (cityId, owner) ->
                "城池「$cityId」归属「${owner ?: "无主"}」"
            }
            return ReportRequest(
                templateId = templateId,
                winnerSideId = summary.winnerSideId,
                winnerName = summary.winnerSideId?.let { sideNames[it] ?: it },
                loserSideId = summary.loserSideId,
                loserName = summary.loserSideId?.let { sideNames[it] ?: it },
                sideNames = sideNames.values.sorted(),
                casualtyLines = casualtyLines,
                cityLines = cityLines,
                durationText = "历时 ${summary.durationTurns} 回合",
                deviationLevel = deviations.maxSeverityLevel(),
                deviationNotes = deviations.map { it.description },
            )
        }

        /** 偏差表最重等级：空表按吻合（MATCH）收口，不猜偏差。 */
        private fun List<BattleOutcomeSummaryContract.Deviation>.maxSeverityLevel():
            BattleOutcomeSummaryContract.DeviationLevel {
            if (isEmpty()) return BattleOutcomeSummaryContract.DeviationLevel.MATCH
            return maxByOrNull { it.level.ordinal }!!.level
        }

        /** 损耗数值成文：整数去小数尾，非整数保留两位；不做四舍五入外的修饰。 */
        private fun formatLoss(loss: Double): String {
            val rounded = Math.round(loss * 100.0) / 100.0
            return if (rounded == Math.floor(rounded)) rounded.toLong().toString() else "%.2f".format(rounded)
        }

        /** 部分装配摘要成文：已有槽位逐条列出，缺位不补等级措辞。 */
        private fun assemblePartialSummary(summary: BattleOutcomeSummaryContract.BattleSummary): String {
            val winner = summary.winnerSideId?.let { summary.sideNames[it] ?: it } ?: PLACEHOLDER_WINNER
            val loser = summary.loserSideId?.let { summary.sideNames[it] ?: it } ?: PLACEHOLDER_LOSER
            val sides = summary.sideNames.values.sorted().ifEmpty { PLACEHOLDER_SIDES }
            val casualties = summary.sideLosses.entries.sortedBy { it.key }.map { (id, loss) ->
                "「${summary.sideNames[id] ?: id}」损耗 ${formatLoss(loss)}"
            }.ifEmpty { listOf(PLACEHOLDER_CASUALTIES) }
            val cities = summary.finalHoldings.entries.sortedBy { it.key }.map { (cityId, owner) ->
                "城池「$cityId」归属「${owner ?: "无主"}」"
            }.ifEmpty { listOf(PLACEHOLDER_CITIES) }
            val duration = if (summary.durationTurns > 0) "历时 ${summary.durationTurns} 回合" else PLACEHOLDER_DURATION
            return "${winner} 胜 $loser。对阵：$sides。$duration。" +
                "伤亡：${casualties.joinToString("、")}。城池：${cities.joinToString("、")}。"
        }

        /** 部分装配下槽位缺位判定：偏差提示恒缺位（Partial 未做比对）。 */
        private fun isPartialSlotAbsent(slot: ReportSlot, summary: BattleOutcomeSummaryContract.BattleSummary): Boolean =
            when (slot) {
                ReportSlot.WINNER -> summary.winnerSideId == null
                ReportSlot.LOSER -> summary.loserSideId == null
                ReportSlot.SIDES -> summary.sideNames.isEmpty()
                ReportSlot.CASUALTIES -> summary.sideLosses.isEmpty()
                ReportSlot.CITIES -> summary.finalHoldings.isEmpty()
                ReportSlot.DURATION -> summary.durationTurns <= 0
                ReportSlot.DEVIATION_NOTE -> true
            }
    }
}

/**
 * 战报装配纯函数顾问（归功能侧）：规则收口在 [BattleReportComposerContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 * 〔写法口径·勿回退〕同 [BattleOutcomeSummaryAdvisor]：实现体内一律用全限定嵌套类型，
 * 不裸写嵌套类型、不用 typealias 绕行。
 */
object BattleReportComposerAdvisor : BattleReportComposerContract {

    /** 装配门面：委托 [BattleReportComposerContract.Contract.compose]，纯函数无附加状态。 */
    fun compose(request: BattleReportComposerContract.ReportRequest): BattleReportComposerContract.ComposerResult =
        BattleReportComposerContract.Contract.compose(request)

    /** raw 装配门面：委托 [BattleReportComposerContract.Contract.composeRaw]。 */
    fun composeRaw(templateId: String, slots: Map<BattleReportComposerContract.ReportSlot, Any?>): BattleReportComposerContract.ComposerResult =
        BattleReportComposerContract.Contract.composeRaw(templateId, slots)

    /** W38 战果映射门面：委托 [BattleReportComposerContract.Contract.composeOutcome]。 */
    fun composeOutcome(
        result: BattleOutcomeSummaryContract.BattleOutcomeResult,
        templateId: String = BattleReportComposerContract.Contract.DEFAULT_TEMPLATE_ID,
    ): BattleReportComposerContract.ComposerResult = BattleReportComposerContract.Contract.composeOutcome(result, templateId)
}
