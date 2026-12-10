package io.legado.app.core.a2.sorter2

import java.util.Comparator

/**
 * 多级稳定排序内核：多键升降序、空值位次、本地化比较钩子、稳定并列保序。
 *
 * 纯函数、不可变入参出参；不读系统状态、不联网、不做 IO。稳定保序由最后一道
 * “原始下标升序”兜底：所有键并列时次序与入参一致，不依赖平台排序器的稳定性实现。
 * 平台依赖仅限 [java.util.Comparator] 接口本身。
 */
object StableSorter2 {

    /** 带下标的记录壳：稳定并列兜底用原始下标，不入回执。 */
    private data class IndexedRecord<T>(val index: Int, val item: T)

    /**
     * 多级排序入口。
     *
     * @param records 待排记录序列；空序列合法，返空回执
     * @param specs 键规格序列，前列优先；空规格判 [SortMark2.INVALID]，原样返回
     * @param textCompare 本地化文本比较钩子：上层可注入 Collator 口径（拼音 / 笔画 /
     * 区域排序），缺省走码点序；钩子必须是纯函数，返回负 / 零 / 正对应 a<b / a=b / a>b
     */
    fun <T> sort(
        records: List<T>,
        specs: List<SortKeySpec2<T>>,
        textCompare: (String, String) -> Int = { a, b -> a.compareTo(b) },
    ): SortOutcome2<T> {
        if (specs.isEmpty()) {
            return SortOutcome2(records.toList(), 0, 0, 0, SortMark2.INVALID)
        }

        // 先把每记录每键的取值抽出归一：NaN / 无穷钳到 0.0 并打钳制标记。
        var clamped = false
        val extracted: List<List<SortKeyValue2>> = records.map { rec ->
            specs.map { spec ->
                when (val raw = spec.extract(rec)) {
                    is SortKeyValue2.Num2 -> {
                        if (!raw.raw.isFinite() || raw.raw.isNaN()) {
                            clamped = true
                            SortKeyValue2.Num2(0.0)
                        } else {
                            raw
                        }
                    }
                    else -> raw
                }
            }
        }

        var assumed = false
        extracted.forEach { row -> if (row.any { it.isMissing() }) assumed = true }

        val comparator = Comparator<IndexedRecord<T>> { a, b ->
            for (k in specs.indices) {
                val cmp = compareValues(extracted[a.index][k], extracted[b.index][k], specs[k], textCompare)
                if (cmp != 0) {
                    return@Comparator if (specs[k].direction == SortDirection2.DESC) -cmp else cmp
                }
            }
            // 全键并列：原始下标升序，保证稳定。
            a.index.compareTo(b.index)
        }

        val ordered = stableMergeSort(records.mapIndexed { i, r -> IndexedRecord(i, r) }, comparator)

        // 对账：含空键记录数；有序序列里与前一条全键并列的对数。
        var missingCount = 0
        extracted.forEach { row -> if (row.any { it.isMissing() }) missingCount += 1 }

        var tieCount = 0
        var prevTuple: List<SortKeyValue2>? = null
        ordered.forEach { indexed ->
            val tuple = extracted[indexed.index]
            if (prevTuple != null && tuplesEqual(prevTuple!!, tuple)) tieCount += 1
            prevTuple = tuple
        }

        val mark = when {
            clamped -> SortMark2.CLAMPED
            assumed -> SortMark2.ASSUMED
            else -> SortMark2.PLAIN
        }
        return SortOutcome2(
            ordered = ordered.map { it.item },
            keyCount = specs.size,
            missingCount = missingCount,
            tieCount = tieCount,
            mark = mark,
        )
    }

    /** 单键便捷入口：等价于 [sort] 只挂一条规格。 */
    fun <T> single(
        records: List<T>,
        spec: SortKeySpec2<T>,
        textCompare: (String, String) -> Int = { a, b -> a.compareTo(b) },
    ): SortOutcome2<T> = sort(records, listOf(spec), textCompare)

    /** 两键取值比较；空值位次先于方向，族序确定性兜底跨族比较。 */
    private fun compareValues(
        va: SortKeyValue2,
        vb: SortKeyValue2,
        spec: SortKeySpec2<*>,
        textCompare: (String, String) -> Int,
    ): Int {
        val missingA = va.isMissing()
        val missingB = vb.isMissing()
        if (missingA && missingB) return 0
        if (missingA) return if (spec.nulls == NullPlacement2.FIRST) -1 else 1
        if (missingB) return if (spec.nulls == NullPlacement2.FIRST) 1 else -1

        val familyCmp = va.family.ordinal.compareTo(vb.family.ordinal)
        if (familyCmp != 0) return familyCmp

        return when (va) {
            is SortKeyValue2.Num2 -> va.raw.compareTo((vb as SortKeyValue2.Num2).raw)
            is SortKeyValue2.Text2 -> textCompare(va.raw, (vb as SortKeyValue2.Text2).raw)
            SortKeyValue2.Missing2 -> 0
        }
    }

    /** 全键元组相等判定：并列计数口径。 */
    private fun tuplesEqual(a: List<SortKeyValue2>, b: List<SortKeyValue2>): Boolean {
        if (a.size != b.size) return false
        return a.zip(b).all { (x, y) ->
            when (x) {
                is SortKeyValue2.Num2 -> y is SortKeyValue2.Num2 && x.raw == y.raw
                is SortKeyValue2.Text2 -> y is SortKeyValue2.Text2 && x.raw == y.raw
                SortKeyValue2.Missing2 -> y is SortKeyValue2.Missing2
            }
        }
    }

    /**
     * 自底向上归并排序：相等时左段先出，天然稳定；不调用平台排序器，稳定性口径自证。
     */
    private fun <T> stableMergeSort(input: List<T>, cmp: Comparator<T>): List<T> {
        if (input.size <= 1) return input.toList()
        val mid = input.size / 2
        val left = stableMergeSort(input.subList(0, mid), cmp)
        val right = stableMergeSort(input.subList(mid, input.size), cmp)
        val out = ArrayList<T>(input.size)
        var i = 0
        var j = 0
        while (i < left.size && j < right.size) {
            if (cmp.compare(left[i], right[j]) <= 0) out.add(left[i++]) else out.add(right[j++])
        }
        while (i < left.size) out.add(left[i++])
        while (j < right.size) out.add(right[j++])
        return out
    }
}
