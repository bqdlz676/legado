package io.legado.app.core.geoevolve.span

/**
 * 沿革区间内置样本表：只读快照，仅供夹具 / 演示与解析层默认回退使用。
 *
 * 为什么内置样本而不接全量沿革库：纯计算件不读网络、不读资源文件；真实沿革段由
 * 接线层多源汇总后以 [EvolveSpan] 列表传入门面，样本表只覆盖单测与演示所需少量条目。
 */
object EvolveTable {

    /** 样本区间清单；登记顺序不参与合并与排序，解析层一律按规则重排。 */
    val SAMPLE: List<EvolveSpan> = listOf(
        EvolveSpan(placeName = "成都", startYear = -311, endYear = -206),
        EvolveSpan(placeName = "成都", startYear = 221, endYear = 263),
        EvolveSpan(placeName = "建业", startYear = 229, endYear = 280),
        EvolveSpan(placeName = "太原", startYear = 316, endYear = 396),
        EvolveSpan(placeName = "建康", startYear = 317, endYear = 589),
        EvolveSpan(placeName = "长安", startYear = -202, endYear = 220),
        // 末年史载存疑：开口区间，合并时与后继段相接即并入，末端保留开口标记。
        EvolveSpan(placeName = "辽东", startYear = 600, endYear = null),
    )
}
