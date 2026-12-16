package io.legado.app.core.text.normalize

/**
 * 归一档位三档：严格 / 通行 / 宽松；默认通行，档位常量集中在 companion 区。
 *
 * 为什么分档：归一是「召回 vs 误合并」的权衡——档位越松，同义词合并越多、检索召回越宽，
 * 但也越容易把本有别的字并成一字。匹配层按场景选档：专名精配走严格，普通检索走通行，
 * 古籍通假 / 避讳宽检走宽松。纯 JVM 不可变枚举，不读配置、不持状态。
 *
 * 〔分组口径〕[groups] 列出本档启用的映射表分组；标点统一另由 [unifyPunct] 开关，
 * 与映射分组同口径但单独留痕，便于排查标点被并轨的命中。
 */
enum class NormalizeProfile(
    /** 档位中文名，写进结果留痕供回源核对。 */
    val label: String,
    /** 本档启用的映射分组（繁简 / 异体 / 避讳 / 标点）。 */
    val groups: Set<String>,
    /** 本档是否启用标点统一；严格 / 通行保留原标点，避免过早并轨。 */
    val unifyPunct: Boolean,
) {

    // 枚举条目先于 companion 初始化，构造参数不能引用 companion 常量；分组名以字面量落位，
    // 与下方 companion 公开常量同值（外部仍按 NormalizeProfile.GROUP_* 取用）。

    /** 严格：只繁简折叠，异体 / 避讳 / 标点全不动，专名精配口径。 */
    STRICT("严格", setOf("trad"), unifyPunct = false),

    /** 通行：繁简 + 异体字并轨；出厂默认档，兼顾召回与字面精度。 */
    COMMON("通行", setOf("trad", "variant"), unifyPunct = false),

    /** 宽松：通行口径另加避讳缺笔补正与标点统一；古籍宽检口径，误合并风险最高。 */
    LOOSE(
        "宽松",
        setOf("trad", "variant", "taboo", "punct"),
        unifyPunct = true,
    );

    /** 某分组映射表是否在本档启用；分组名未登记一律不启用，保守口径。 */
    fun accepts(group: String): Boolean = group in groups

    companion object {
        /** 繁简分组：繁体 → 简体正体（如 後 → 后）。 */
        const val GROUP_TRAD: String = "trad"

        /** 异体分组：俗体 / 异体 → 正体（如 菴 → 庵）。 */
        const val GROUP_VARIANT: String = "variant"

        /** 避讳分组：避讳缺笔 / 代字 → 本字（如 玄 → 元 的反向回补，按台账方向定）。 */
        const val GROUP_TABOO: String = "taboo"

        /** 标点分组：异体标点并轨（全半角、弯直引号等）。 */
        const val GROUP_PUNCT: String = "punct"

        /** 出厂缺省档位：通行；与 [Default] 同值，供接线层显式传「内核默认」。 */
        val DEFAULT: NormalizeProfile = COMMON

        /** 显式默认档别名：构造器默认值引用此名，避免直接挂枚举条目造成循环观感。 */
        val Default: NormalizeProfile = DEFAULT
    }
}
