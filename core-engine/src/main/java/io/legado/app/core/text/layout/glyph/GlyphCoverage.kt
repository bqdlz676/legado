package io.legado.app.core.text.layout.glyph

/**
 * 单码点的字体覆盖档位。
 *
 * 三档互斥：先问系统字体，再问内置字库，两处都无才算无处可显。
 * 判定顺序不可颠倒——系统已收录的字不必占用内置字库子集预算。
 */
enum class Coverage {

    /** 系统字体可直接显示，渲染层无需介入内置字库。 */
    DISPLAYABLE,

    /** 系统缺字、内置字库收录，渲染时须挂内置字体回落。 */
    BUILTIN,

    /** 两处都无，任何已接字库都显不出来，交回退链与兜底替换处理。 */
    UNRENDERABLE,
}

/**
 * 码点收录判定器：传入码点，返回对应字库是否收录。
 *
 * 为什么用函数式接口注入：字库集合的来源（系统字体探测、内置子集清单、资产扫描）
 * 属于接线层职责；本包是纯算法内核，不读文件、不碰平台字体 API，集合口径由上层给。
 */
fun interface GlyphJudge {

    /** 收录返回 true；未收录返回 false。判定器自身不抛缺字异常。 */
    fun contains(codePoint: Int): Boolean
}

/**
 * 覆盖裁决：按「系统 → 内置 → 无处可显」顺序出档。
 */
object GlyphCoverage {

    /**
     * @param codePoint 待裁码点（Unicode 码点，非 UTF-16 单元）。
     * @param system 系统字体收录判定器。
     * @param builtin 内置字库收录判定器。
     */
    fun resolve(codePoint: Int, system: GlyphJudge, builtin: GlyphJudge): Coverage {
        if (system.contains(codePoint)) return Coverage.DISPLAYABLE
        if (builtin.contains(codePoint)) return Coverage.BUILTIN
        return Coverage.UNRENDERABLE
    }
}
