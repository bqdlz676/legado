package io.legado.app.core.host.bellform

/**
 * bellform 形制汇总宿主：对一批判定结果做分类计数与均值聚合。
 * 适用条件：输入为 BellformHost 产出的 FormResult 列表，允许混入非法样本。
 * 聚合口径：非法样本只计入 invalidCount，不参与比例均值，避免残件拉偏图谱概览。
 */
class BellformStats {

    /** 汇总入口：遍历一次同时完成计数、分类分桶与均值累加，避免多趟扫描。 */
    fun tally(results: List<FormResult>): FormStats {
        val byClass = mutableMapOf<FormClass, Int>()
        var valid = 0
        var invalid = 0
        var ratioSum = 0.0
        var symmetrySum = 0.0
        for (result in results) {
            val bucket = byClass[result.formClass] ?: 0
            byClass[result.formClass] = bucket + 1
            if (result.error == FormError.OK) {
                valid += 1
                ratioSum += result.bellyToRim
                symmetrySum += result.symmetry
            } else {
                invalid += 1
            }
        }
        val avgRatio = if (valid > 0) ratioSum / valid else 0.0
        val avgSymmetry = if (valid > 0) symmetrySum / valid else 0.0
        return FormStats(
            total = results.size,
            valid = valid,
            invalidCount = invalid,
            byClass = byClass.toMap(),
            avgBellyToRim = avgRatio,
            avgSymmetry = avgSymmetry
        )
    }

    /** 单类计数：供图谱按形制标签下钻查看，未出现的分类返回零而不是缺键。 */
    fun countByClass(results: List<FormResult>, target: FormClass): Int {
        var count = 0
        for (result in results) {
            if (result.formClass == target) {
                count += 1
            }
        }
        return count
    }

    /** 有效样本占比：空列表返回零，避免除零；占比仅作概览展示不参与判定。 */
    fun validRatio(results: List<FormResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        var valid = 0
        for (result in results) {
            if (result.error == FormError.OK) {
                valid += 1
            }
        }
        return valid.toDouble() / results.size
    }

    /** 分类排序键：按编号稳定排列，保证多次汇总的展示顺序一致。 */
    fun orderedClasses(): List<FormClass> {
        return FormClass.values().toList()
    }

    /** 分类占比：返回每类计数占有效样本的比例，空概览返回空表。 */
    fun classFractions(results: List<FormResult>): Map<FormClass, Double> {
        val total = results.count { it.error == FormError.OK }
        val out = mutableMapOf<FormClass, Double>()
        if (total == 0) {
            return out
        }
        for (entry in tally(results).byClass) {
            out[entry.key] = entry.value.toDouble() / total
        }
        return out
    }

    /** 最常见分类：空列表返回异形待考，保证卡片总有标签可填。 */
    fun mostCommonClass(results: List<FormResult>): FormClass {
        if (results.isEmpty()) {
            return FormClass.ABNORMAL
        }
        return tally(results).byClass.entries.maxByOrNull { it.value }?.key ?: FormClass.ABNORMAL
    }

    /** 规整度分级计数：按模型层三档分桶，供概览查看器形规整分布。 */
    fun symmetryGradeCounts(results: List<FormResult>): Map<SymmetryGrade, Int> {
        val counts = mutableMapOf<SymmetryGrade, Int>()
        for (result in results) {
            if (result.error != FormError.OK) {
                continue
            }
            val grade = symmetryGradeOf(result.symmetry)
            counts[grade] = (counts[grade] ?: 0) + 1
        }
        return counts
    }

    /** 平均足身比：仅汇总有效样本，空概览返回零，避免残件拉偏均值。 */
    fun avgLegToBelly(results: List<FormResult>): Double {
        val valid = results.filter { it.error == FormError.OK }
        if (valid.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (result in valid) {
            sum += result.legToBelly
        }
        return sum / valid.size
    }
}
