package io.legado.app.core.a2.tpl2

/**
 * 占位替换内核（纯计算）。
 *
 * 职责边界：只吃 [String] 与变量表 [Map]，不读文件、不接 IO、不持线程；
 * 覆盖 `${name}` 占位识别、缺值兜底串、嵌套占位限制、非法占位标注。
 * 单次替换收口：插入的变量值与兜底串原样落位，不再回扫其中是否含占位。
 */
object TplKernel2 {

    /**
     * 按变量表渲染模板。
     *
     * @param template 含 `${name}` 占位的模板串
     * @param vars 变量键值表
     * @param fallback 缺值兜底串；默认空串
     * @return 替换回执；非法占位整段原文保留，不进正式渲染口径
     */
    fun render(template: String, vars: Map<String, String>, fallback: String = ""): Tpl2Result2 {
        val output = StringBuilder(template.length)
        val slots = mutableListOf<Tpl2Slot2>()
        var replaced = 0
        var missing = 0
        var illegal = 0
        var assumed = false
        var clamped = false
        var invalid = false
        var i = 0
        val n = template.length

        while (i < n) {
            val ch = template[i]
            if (ch == '$' && i + 1 < n && template[i + 1] == '{') {
                val open = i
                var j = i + 2
                var nested = false
                while (j < n && template[j] != '}') {
                    if (template[j] == '$' && j + 1 < n && template[j + 1] == '{') nested = true
                    j++
                }
                if (j >= n) {
                    // 未闭合占位：原始片段整段保留，记非法。
                    val raw = template.substring(open)
                    output.append(raw)
                    slots.add(Tpl2Slot2("", raw, slots.size, resolved = false, mark = Tpl2Mark2.INVALID))
                    illegal++
                    invalid = true
                    i = n
                    break
                }
                val name = template.substring(i + 2, j)
                val raw = template.substring(open, j + 1)
                when {
                    nested -> {
                        output.append(raw)
                        slots.add(Tpl2Slot2(name, raw, slots.size, resolved = false, mark = Tpl2Mark2.INVALID))
                        illegal++
                        invalid = true
                    }
                    !Name2.isValidName(name) -> {
                        output.append(raw)
                        slots.add(Tpl2Slot2(name, raw, slots.size, resolved = false, mark = Tpl2Mark2.INVALID))
                        illegal++
                        invalid = true
                    }
                    else -> {
                        val clampedName = Name2.clampName(name)
                        val wasClamped = clampedName.length != name.length
                        if (wasClamped) clamped = true
                        val value = vars[clampedName]
                        if (value != null) {
                            output.append(value)
                            slots.add(
                                Tpl2Slot2(
                                    name = clampedName,
                                    raw = raw,
                                    index = slots.size,
                                    resolved = true,
                                    mark = if (wasClamped) Tpl2Mark2.CLAMPED else Tpl2Mark2.PLAIN,
                                ),
                            )
                            replaced++
                        } else {
                            output.append(fallback)
                            slots.add(
                                Tpl2Slot2(
                                    name = clampedName,
                                    raw = raw,
                                    index = slots.size,
                                    resolved = false,
                                    mark = Tpl2Mark2.ASSUMED,
                                ),
                            )
                            missing++
                            assumed = true
                        }
                    }
                }
                i = j + 1
            } else {
                output.append(ch)
                i++
            }
        }

        val mark = when {
            invalid -> Tpl2Mark2.INVALID
            clamped -> Tpl2Mark2.CLAMPED
            assumed -> Tpl2Mark2.ASSUMED
            else -> Tpl2Mark2.PLAIN
        }
        return Tpl2Result2(
            output = output.toString(),
            slots = slots,
            replacedCount = replaced,
            missingCount = missing,
            illegalCount = illegal,
            mark = mark,
        )
    }
}
