package io.legado.app.core.text.normalize

/**
 * 字面归一规则封闭类：映射 / 剔零宽 / 统一标点三类互斥；规则 id 进 hits 供回源排查。
 *
 * 为什么做成 sealed 而不是布尔开关：归一口径会被匹配层、检索层、注疏层三处复用，
 * 规则种类必须一处定义、分支穷尽；纯 JVM 不可变对象，不读资产、不持平台状态。
 *
 * 〔与数据侧划界〕本件只定义规则种类与规则 id；具体源字形 → 正字的灌表归后续数据单，
 * 由 [NormalizeTable] 注入，本内核不内置任何字表。
 */
sealed class NormalizeRule {

    /** 规则 id：进 [NormalizeHit.ruleId]，命中排查时可直接定位是哪一类口径改的字。 */
    abstract val id: String

    /** 一句原因：写明这条规则为什么存在，供复核与回源，不写百分比、不写实现细节。 */
    abstract val why: String

    /**
     * 字面映射：源键在注入表内配对，[target] 为归一后的正字（匹配层拿正字 id 入口）。
     *
     * @param target 归一目标正字；等长 / 变长由表数据决定，下标对齐口径归上层比对层。
     * @param id 规则分组标识（繁简 / 异体 / 避讳 / 标点），与 [NormalizeProfile] 分组对齐。
     * @param why 一句规则依据。
     */
    data class MapTo(
        val target: CharSequence,
        override val id: String,
        override val why: String,
    ) : NormalizeRule()

    /**
     * 剔除零宽字符：不可见拼接符（零宽空格 / 连接符 / BOM 等）不进正字比对，
     * 留在文中会把同一个词切成两段，故任何档位下都先剥掉。
     */
    data object DropZeroWidth : NormalizeRule() {
        override val id: String = RULE_DROP_ZERO_WIDTH
        override val why: String = "剔除零宽字符：不可见拼接符不进正字比对，避免同词被切成两段"
    }

    /**
     * 统一异体标点：全半角、弯直引号等在检索与命中口径上并轨；仅宽松档启用，
     * 严格 / 通行档保留原标点，避免把本有语义差别的标点提前合并。
     */
    data object UnifyPunct : NormalizeRule() {
        override val id: String = RULE_UNIFY_PUNCT
        override val why: String = "统一异体标点：全半角与弯直引号在检索命中口径上并轨"
    }

    companion object {
        /** 剔零宽规则 id：与 [DropZeroWidth.id] 同源，供表外分支对照。 */
        const val RULE_DROP_ZERO_WIDTH: String = "drop-zero-width"

        /** 统一标点规则 id：与 [UnifyPunct.id] 同源，供表外分支对照。 */
        const val RULE_UNIFY_PUNCT: String = "unify-punct"
    }
}
