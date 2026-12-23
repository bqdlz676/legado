package io.legado.app.core.a11yspeak.verbosity

/**
 * 可播报片段角色：与详略档位画像表配合，决定某角色在该档是否成文。
 */
enum class VerboseRole {
    /** 标题。 */
    TITLE,

    /** 正文段。 */
    BODY,

    /** 夹批 / 注文。 */
    NOTE,

    /** 引文 / 对话。 */
    QUOTE,

    /** 页码 / 进度块。 */
    PAGE,
}

/**
 * 档位画像（不可变）：收录角色集合 + 片段上限 + 档位短名。
 *
 * @param level 画像对应的详略档位。
 * @param includedRoles 本档保留的角色；不在集合内的角色被过滤。
 * @param maxFragments 本档成文片段上限；[Int.MAX_VALUE] 表示不封顶。
 * @param tag 档位短名，供播报标签与留痕展示。
 */
data class LevelProfile(
    val level: VerbosityLevel,
    val includedRoles: Set<VerboseRole>,
    val maxFragments: Int,
    val tag: String,
)

/**
 * 三档画像表与角色规范序。
 *
 * 为什么表与档分离：调收录口径只改本表，不动编排算法；角色规范序同时供档位切换重排归位。
 */
object LevelProfiles {

    /** 简读画像：标题 + 正文，上限 8 段。 */
    val BRIEF: LevelProfile = LevelProfile(
        level = VerbosityLevel.BRIEF,
        includedRoles = setOf(VerboseRole.TITLE, VerboseRole.BODY),
        maxFragments = 8,
        tag = "简读",
    )

    /** 常读画像：标题 + 正文 + 夹批，上限 16 段。 */
    val STANDARD: LevelProfile = LevelProfile(
        level = VerbosityLevel.STANDARD,
        includedRoles = setOf(VerboseRole.TITLE, VerboseRole.BODY, VerboseRole.NOTE),
        maxFragments = 16,
        tag = "常读",
    )

    /** 全读画像：全部角色，不封顶。 */
    val FULL: LevelProfile = LevelProfile(
        level = VerbosityLevel.FULL,
        includedRoles = VerboseRole.values().toSet(),
        maxFragments = Int.MAX_VALUE,
        tag = "全读",
    )

    /** 角色规范序：重排时按此序归位，标题 → 正文 → 夹批 → 引用 → 页码。 */
    val ROLE_ORDER: List<VerboseRole> = listOf(
        VerboseRole.TITLE,
        VerboseRole.BODY,
        VerboseRole.NOTE,
        VerboseRole.QUOTE,
        VerboseRole.PAGE,
    )

    /** 按档位取画像；未知档位理论上不会出现，防御性回落常读。 */
    fun forLevel(level: VerbosityLevel): LevelProfile = when (level) {
        VerbosityLevel.BRIEF -> BRIEF
        VerbosityLevel.STANDARD -> STANDARD
        VerbosityLevel.FULL -> FULL
    }

    /**
     * 按角色规范序重排：同角色内保持输入原始顺序（稳定序），不按文本长度或哈希漂移。
     */
    fun reorderByRole(fragments: List<VerboseFragment>): List<VerboseFragment> {
        val rank = ROLE_ORDER.withIndex().associate { (index, role) -> role to index }
        // sortedBy 为稳定排序：同角色内保持输入原始顺序，无需次级键兜底。
        return fragments.sortedBy { rank.getValue(it.role) }
    }
}
