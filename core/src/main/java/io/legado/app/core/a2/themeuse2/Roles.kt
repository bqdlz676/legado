package io.legado.app.core.a2.themeuse2

/**
 * 语义角色：背景 / 前景 / 强调 / 边框。
 * 上层按角色取色而不是认具体色值，换肤时只换角色映射，不动调用点。
 */
enum class Role { BACKGROUND, FOREGROUND, ACCENT, BORDER }

/**
 * 单角色落盘结果。
 *
 * @param argb 最终色值（0xAARRGGBB 打包 Int）
 * @param missing true＝该角色缺输入，已回落本角色中性默认色
 */
data class RoleColor(val argb: Int, val missing: Boolean)

/**
 * 角色色装配：四角色逐个落一个 ARGB 整型。
 *
 * 缺角色不抛空：标 [RoleColor.missing] 回落中性默认。为什么不跨角色借色派生——本层只做
 * 角色到色值的映射登记，色相协调归 [Dark] 与上层主题装配，映射层不混入配色判断，避免
 * 背景的灰偏进前景。
 */
class Roles(input: Map<Role, Int> = emptyMap()) {

    private val resolved: Map<Role, RoleColor>

    /** 缺输入被回落中性默认的角色条数。 */
    val missingCount: Int

    init {
        val builder = HashMap<Role, RoleColor>()
        var missing = 0
        for (role in Role.entries) {
            val raw = input[role]
            if (raw == null) {
                builder[role] = RoleColor(defaultColor(role), missing = true)
                missing++
            } else {
                builder[role] = RoleColor(raw, missing = false)
            }
        }
        resolved = builder
        missingCount = missing
    }

    /** 取某角色落盘结果；四角色在构造时全部填满，不存在缺键。 */
    fun role(r: Role): RoleColor = resolved.getValue(r)

    /** 取某角色 ARGB 整型；等价于 role(r).argb，供上层直接上色。 */
    fun argb(r: Role): Int = role(r).argb

    /** 全部被标 missing 的角色，供上层判断这套色板有几个槽是回落的。 */
    fun missingRoles(): List<Role> = Role.entries.filter { resolved.getValue(it).missing }

    private fun defaultColor(role: Role): Int = when (role) {
        Role.BACKGROUND -> 0xFFF5EFE3.toInt()
        Role.FOREGROUND -> 0xFF2A251E.toInt()
        Role.ACCENT -> 0xFF9A6A33.toInt()
        Role.BORDER -> 0xFFB8AC96.toInt()
    }
}
