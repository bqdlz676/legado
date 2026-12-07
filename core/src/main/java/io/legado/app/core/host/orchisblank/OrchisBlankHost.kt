package io.legado.app.core.host.orchisblank

/**
 * 兰纹空态兜底主机：六种异常输入各给一个确定的可见结果对象。
 *
 * 纯 JVM；nowMs 由调用方注入，主机不持有可变时钟。
 * 兜底原则：不返回 null、不崩溃；任何输入都落到 Ready / Degraded / Empty / Failed 之一。
 */
class OrchisBlankHost {

    private companion object {
        /** 平均间距小于 1 毫米视为极密，纹样挤成一团。 */
        const val DENSE_GAP = 1.0

        /** 平均间距大于 500 毫米视为极疏，纹样散成孤点。 */
        const val SPARSE_GAP = 500.0

        /** 全等判定容差，吸收浮点描样误差。 */
        const val EQUAL_EPS = 1e-9
    }

    /**
     * 由样本列表自动识别兜底场景。
     *
     * 判定优先级（高到低）：空列表 → 坐标全 NaN → 单样本 → 全相同 → 极密 → 极疏。
     * 优先级先于特征重叠：单样本必然全等，故先判单样本，保证两个场景码都可达。
     */
    fun resolve(samples: List<BlankSample>, nowMs: Long): BlankState {
        if (samples.isEmpty()) {
            return BlankState.Degraded(modelFor(1, nowMs), "empty_list")
        }
        if (allCoordsNaN(samples)) {
            return BlankState.Degraded(modelFor(3, nowMs), "coords_all_nan")
        }
        if (samples.size == 1) {
            return BlankState.Degraded(modelFor(4, nowMs), "single_sample")
        }
        if (allIdentical(samples)) {
            return BlankState.Degraded(modelFor(2, nowMs), "all_identical")
        }
        val meanGap = samples.map { it.gap }.sum() / samples.size
        if (meanGap < DENSE_GAP) {
            return BlankState.Degraded(modelFor(5, nowMs), "too_dense")
        }
        if (meanGap > SPARSE_GAP) {
            return BlankState.Degraded(modelFor(6, nowMs), "too_sparse")
        }
        return BlankState.Ready(modelFor(0, nowMs))
    }

    /** 按场景码直接取兜底对象；码 1–6 合法，其余记 Failed。 */
    fun resolveCode(code: Int, nowMs: Long): BlankState {
        if (code !in 1..6) {
            return BlankState.Failed(reason = "scene_unknown", nowMs = nowMs)
        }
        return BlankState.Degraded(modelFor(code, nowMs), "explicit_scene")
    }

    /** 坐标全 NaN：每条样本的 x 与 y 都不是数值。 */
    private fun allCoordsNaN(samples: List<BlankSample>): Boolean =
        samples.all { it.x.isNaN() && it.y.isNaN() }

    /** 全相同：间距、角度、坐标两两相等（容差内）。 */
    private fun allIdentical(samples: List<BlankSample>): Boolean {
        val first = samples.first()
        return samples.all {
            kotlin.math.abs(it.gap - first.gap) <= EQUAL_EPS &&
                kotlin.math.abs(it.angle - first.angle) <= EQUAL_EPS &&
                kotlin.math.abs(it.x - first.x) <= EQUAL_EPS &&
                kotlin.math.abs(it.y - first.y) <= EQUAL_EPS
        }
    }

    /** 场景码到兜底文案的唯一映射；新增场景只改这一张表。 */
    private fun modelFor(code: Int, nowMs: Long): BlankModel = when (code) {
        1 -> BlankModel(
            code = 1,
            key = "orchis.blank.empty_list",
            title = "兰纹样本为空",
            suggestion = "还没有描入任何纹样：请先添加样本，再回看形态排布。",
            visible = true,
            nowMs = nowMs,
        )
        2 -> BlankModel(
            code = 2,
            key = "orchis.blank.all_identical",
            title = "纹样完全相同",
            suggestion = "所有样本都重合在一处：请拉开间距或变换朝向，纹样才有层次。",
            visible = true,
            nowMs = nowMs,
        )
        3 -> BlankModel(
            code = 3,
            key = "orchis.blank.coords_nan",
            title = "坐标无法定位",
            suggestion = "样本坐标缺失成非数值：请重新描点，确认坐标读取成功。",
            visible = true,
            nowMs = nowMs,
        )
        4 -> BlankModel(
            code = 4,
            key = "orchis.blank.single",
            title = "只有一条样本",
            suggestion = "单条样本看不出排布规律：请再补几条同纹样本对照。",
            visible = true,
            nowMs = nowMs,
        )
        5 -> BlankModel(
            code = 5,
            key = "orchis.blank.too_dense",
            title = "纹样过于密集",
            suggestion = "间距过小挤成一团：请放宽间距，避免印刷时粘连。",
            visible = true,
            nowMs = nowMs,
        )
        6 -> BlankModel(
            code = 6,
            key = "orchis.blank.too_sparse",
            title = "纹样过于疏朗",
            suggestion = "间距过大散成孤点：请加密排布，让纹样连成整体。",
            visible = true,
            nowMs = nowMs,
        )
        else -> BlankModel(
            code = 0,
            key = "orchis.blank.normal",
            title = "排布正常",
            suggestion = "样本量与间距都在合理区间。",
            visible = false,
            nowMs = nowMs,
        )
    }
}
