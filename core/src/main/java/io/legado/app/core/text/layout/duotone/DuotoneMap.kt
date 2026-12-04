package io.legado.app.core.text.layout.duotone

/**
 * 角色 → 颜色映射表：给每个角色一套默认套印色，未定义角色回落正文色并标 [ResolvedColor.defaulted]。
 *
 * 〔回落口径〕色表缺角色时不抛空、不留白：一律回落到正文墨色，同时打 defaulted 标记，
 * 上层可据标记识别「此色不是作者指定，而是兜底」。
 * 〔默认口径〕墨正文、朱批点、青注文、黛著录、墨校记、青引文；自定义角色不进默认表。
 */
class DuotoneMap(
    private val entries: Map<TextRole, RoleColor>,
    private val fallback: RoleColor,
) {

    /** 解析结果：实际颜色、是否命中默认表、是否走了回落。 */
    data class ResolvedColor(
        val role: TextRole,
        val color: RoleColor,
        val defaulted: Boolean,
    ) {
        /** 便捷取实际 argb。 */
        val argb: Argb get() = color.argb
    }

    /** 取角色色；表内未命中回落正文色，[ResolvedColor.defaulted] 置真。 */
    fun colorOf(role: TextRole): ResolvedColor {
        val hit = entries[role]
        return if (hit == null) {
            ResolvedColor(role, fallback, defaulted = true)
        } else {
            ResolvedColor(role, hit, defaulted = false)
        }
    }

    /** 表内已定义角色集合，供统计与调试对账。 */
    fun definedRoles(): Set<TextRole> = entries.keys

    companion object {

        /** 默认正文墨色：偏暖的近黑，避免纯黑在绢帛底上过硬。 */
        val BODY_INK: RoleColor = RoleColor(Tone.INK, Argb.opaque(0x1F, 0x1B, 0x16))

        /** 默认朱批点：朱砂红。 */
        val CINNABAR: RoleColor = RoleColor(Tone.CINNABAR, Argb.opaque(0xB2, 0x3A, 0x2E))

        /** 默认青注文：青灰蓝。 */
        val NOTE_CYAN: RoleColor = RoleColor(Tone.CYAN, Argb.opaque(0x2E, 0x6B, 0x7A))

        /** 默认黛著录：深紫灰。 */
        val PROVENANCE_DAI: RoleColor = RoleColor(Tone.DAI, Argb.opaque(0x4A, 0x3F, 0x5C))

        /** 默认墨校记：比正文略浅的墨色，同属墨族。 */
        val COLLATION_INK: RoleColor = RoleColor(Tone.INK, Argb.opaque(0x3A, 0x35, 0x2E))

        /** 默认青引文：比注文略深的青族色。 */
        val QUOTE_CYAN: RoleColor = RoleColor(Tone.CYAN, Argb.opaque(0x35, 0x60, 0x6B))

        /** 内置默认套印表；CUSTOM 不在表内，解析时回落正文。 */
        fun defaults(): DuotoneMap =
            DuotoneMap(
                entries = mapOf(
                    TextRole.BODY to BODY_INK,
                    TextRole.ANNOTATION to CINNABAR,
                    TextRole.NOTE to NOTE_CYAN,
                    TextRole.PROVENANCE to PROVENANCE_DAI,
                    TextRole.COLLATION to COLLATION_INK,
                    TextRole.QUOTE to QUOTE_CYAN,
                ),
                fallback = BODY_INK,
            )
    }
}
