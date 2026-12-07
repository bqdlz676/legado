package io.legado.app.core.host.pondcourtblank

import kotlin.math.isNaN

/**
 * 空态兜底门面：识别六类异常输入，给出确定判定与归一后的安全场景。
 * 设计取向：判定顺序固定（全 NaN → 空园 → 零水面 → 负廊长 → 极巨 → 极微），
 * 同一输入只归一类，保证结果确定、幂等；任何分支都不返回 null、不抛异常。
 */
class BlankHost {

    /** 主入口：判定场景类别并生成兜底结果。 */
    fun classify(scene: BlankScene): BlankVerdict {
        val recovered = recover(scene)
        return when {
            isAllNan(scene) -> BlankVerdict(
                BlankCode.ALL_NAN, "全 NaN", recovered, "景深、游时、水面均为 NaN，已回落为零值", true
            )
            isEmpty(scene) -> BlankVerdict(
                BlankCode.EMPTY, "空园景", recovered, "石数、水面、廊长全为零，按空园兜底", false
            )
            isZeroWater(scene) -> BlankVerdict(
                BlankCode.ZERO_WATER, "零水面", recovered, "水面为零，按无水景场景处理", false
            )
            isNegCorridor(scene) -> BlankVerdict(
                BlankCode.NEG_CORRIDOR, "负廊长", recovered, "廊长为负，已截到零", true
            )
            isHuge(scene) -> BlankVerdict(
                BlankCode.HUGE, "极巨", recovered, "数值超出合理量级，已封顶", true
            )
            isTiny(scene) -> BlankVerdict(
                BlankCode.TINY, "极微", recovered, "数值低于可感知下限，已归一到零", false
            )
            else -> BlankVerdict(BlankCode.OK, "正常", recovered, "输入在合理区间", false)
        }
    }

    /** 批量判定：逐条独立兜底，单条异常不影响其余条目，整体返回确定列表。 */
    fun batchClassify(scenes: List<BlankScene>): List<BlankVerdict> {
        return scenes.map { classify(it) }
    }

    /**
     * 归一兜底：负值与 NaN 回零，极巨封顶，极微归零，其余原样保留。
     * 为什么单独抽出：判定层与回收层解耦，回收规则可被测试单独覆盖，也便于别处复用安全场景。
     */
    fun recover(scene: BlankScene): BlankScene {
        val safeStones = when {
            scene.stones < 0 -> 0
            scene.stones >= BlankConstants.HUGE_STONES -> BlankConstants.HUGE_STONES
            else -> scene.stones
        }
        return BlankScene(
            stones = safeStones,
            water = safeDouble(scene.water),
            corridorLength = safeDouble(scene.corridorLength),
            depth = safeDouble(scene.depth),
            stayMinutes = safeDouble(scene.stayMinutes)
        )
    }

    /** 浮点单值归一：NaN → 0；负 → 0；极巨 → 封顶；极微 → 0；其余保留。 */
    internal fun safeDouble(value: Double): Double {
        if (value.isNaN()) {
            return BlankConstants.SAFE_ZERO
        }
        if (value < 0.0) {
            return BlankConstants.SAFE_ZERO
        }
        if (value >= BlankConstants.HUGE_DOUBLE) {
            return BlankConstants.HUGE_DOUBLE
        }
        if (value > 0.0 && value < BlankConstants.TINY_DOUBLE) {
            return BlankConstants.SAFE_ZERO
        }
        return value
    }

    /** 单值所用回收策略：与 safeDouble 的分支一一对应，供审计行说明。 */
    internal fun policyFor(value: Double): RecoveryPolicy {
        if (value.isNaN() || value < 0.0) {
            return RecoveryPolicy.ZERO_OUT
        }
        if (value >= BlankConstants.HUGE_DOUBLE) {
            return RecoveryPolicy.CAP
        }
        if (value > 0.0 && value < BlankConstants.TINY_DOUBLE) {
            return RecoveryPolicy.NORMALIZE_TINY
        }
        return RecoveryPolicy.KEEP
    }

    /**
     * 字段审计：逐浮点字段记录原值、回收值与策略。
     * 适用条件：批量兜底后界面或 CI 据此核对每处改动；字段名与模型层常量对齐。
     */
    fun audit(scene: BlankScene): List<FieldAudit> {
        val recovered = recover(scene)
        val raws = listOf(scene.water, scene.corridorLength, scene.depth, scene.stayMinutes)
        val safes = listOf(recovered.water, recovered.corridorLength, recovered.depth, recovered.stayMinutes)
        return BlankConstants.DOUBLE_FIELDS.mapIndexed { index, field ->
            FieldAudit(
                field = field,
                raw = raws[index].toString(),
                recovered = safes[index].toString(),
                policy = policyFor(raws[index])
            )
        }
    }

    /**
     * 回收后仍触及封顶阈值的字段数：供判断是否还有极端值需人工处理。
     * 适用条件：只统计浮点字段；石数封顶另按 HUGE_STONES 口径，不在此计数内。
     */
    fun cappedFieldCount(scene: BlankScene): Int {
        val recovered = recover(scene)
        return listOf(recovered.water, recovered.corridorLength, recovered.depth, recovered.stayMinutes)
            .count { it >= BlankConstants.HUGE_DOUBLE }
    }

    /** 类别描述查询：按码取中文口径；未收录码回落“未知”。 */
    fun descriptor(code: Int): CategoryDescriptor {
        return when (code) {
            BlankCode.OK -> CategoryDescriptor(code, "正常", false, "输入在合理区间")
            BlankCode.EMPTY -> CategoryDescriptor(code, "空园景", false, "石水廊全零")
            BlankCode.ZERO_WATER -> CategoryDescriptor(code, "零水面", false, "水面为零")
            BlankCode.NEG_CORRIDOR -> CategoryDescriptor(code, "负廊长", true, "廊长为负需修正")
            BlankCode.ALL_NAN -> CategoryDescriptor(code, "全 NaN", true, "浮点量全缺")
            BlankCode.HUGE -> CategoryDescriptor(code, "极巨", true, "超量级需封顶")
            BlankCode.TINY -> CategoryDescriptor(code, "极微", false, "低于感知下限")
            else -> CategoryDescriptor(code, "未知", true, "未收录类别")
        }
    }

    /** 全 NaN：三个浮点量同时为 NaN；石数是整数口径，不参与 NaN 判定。 */
    internal fun isAllNan(scene: BlankScene): Boolean {
        return scene.water.isNaN() && scene.depth.isNaN() && scene.stayMinutes.isNaN()
    }

    /** 空园景：石数、水面、廊长同时为零。 */
    internal fun isEmpty(scene: BlankScene): Boolean {
        return scene.stones == 0 && scene.water == 0.0 && scene.corridorLength == 0.0
    }

    /** 零水面：水面为零且非空园（空园已在上一层先命中）。 */
    internal fun isZeroWater(scene: BlankScene): Boolean {
        return scene.water == 0.0
    }

    /** 负廊长：廊长小于零；NaN 廊长已被全 NaN 分支先接走。 */
    internal fun isNegCorridor(scene: BlankScene): Boolean {
        return !scene.corridorLength.isNaN() && scene.corridorLength < 0.0
    }

    /** 极巨：任一浮点量达封顶阈值，或石数达整数阈值；NaN 不参与大小比较。 */
    internal fun isHuge(scene: BlankScene): Boolean {
        if (scene.stones >= BlankConstants.HUGE_STONES) {
            return true
        }
        return listOf(scene.water, scene.corridorLength, scene.depth, scene.stayMinutes)
            .any { !it.isNaN() && it >= BlankConstants.HUGE_DOUBLE }
    }

    /** 极微：任一浮点量落在 (0, 极微阈值)；负值与 NaN 已由其他分支处理。 */
    internal fun isTiny(scene: BlankScene): Boolean {
        return listOf(scene.water, scene.corridorLength, scene.depth, scene.stayMinutes)
            .any { !it.isNaN() && it > 0.0 && it < BlankConstants.TINY_DOUBLE }
    }

    /** 六类预置样本：测试与演示直接取用，口径与判定分支一一对应。 */
    fun emptyScene(): BlankScene = BlankScene(0, 0.0, 0.0, 5.0, 10.0)

    fun zeroWaterScene(): BlankScene = BlankScene(6, 0.0, 12.0, 8.0, 20.0)

    fun negCorridorScene(): BlankScene = BlankScene(6, 4.0, -3.5, 8.0, 20.0)

    fun allNanScene(): BlankScene = BlankScene(6, Double.NaN, 9.0, Double.NaN, Double.NaN)

    fun hugeScene(): BlankScene = BlankScene(4, 1.0e13, 20.0, 30.0, 40.0)

    fun tinyScene(): BlankScene = BlankScene(4, 1.0e-12, 20.0, 30.0, 40.0)
}
