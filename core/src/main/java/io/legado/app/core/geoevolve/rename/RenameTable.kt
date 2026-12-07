package io.legado.app.core.geoevolve.rename

/**
 * 古名 → 今名内置样本映射表：只读快照，仅供夹具 / 演示与解析层默认回退使用。
 *
 * 为什么内置样本而不接全量沿革考订库：纯计算件不读网络、不读资源文件；真实沿革链由
 * 接线层多源汇总后以 [RenameLink] 列表传入门面，样本表只覆盖单测与演示所需少量条目。
 * 样本置信度为通行沿革常识下的相对权重，非精确考订值。
 */
object RenameTable {

    /** 样本链清单；登记顺序不参与排序，解析层一律按置信度重排。 */
    val SAMPLE: List<RenameLink> = listOf(
        RenameLink(
            ancient = "姑苏",
            intermediate = null,
            modern = "苏州",
            confidence = 0.92,
        ),
        RenameLink(
            ancient = "大梁",
            intermediate = null,
            modern = "开封",
            confidence = 0.90,
        ),
        RenameLink(
            ancient = "汴州",
            intermediate = null,
            modern = "开封",
            confidence = 0.88,
        ),
        RenameLink(
            ancient = "江州",
            intermediate = null,
            modern = "九江",
            confidence = 0.86,
        ),
        RenameLink(
            ancient = "会稽",
            intermediate = null,
            modern = "绍兴",
            confidence = 0.87,
        ),
        // 三段链：秣陵 → 建业 → 南京，中间名入链径展示。
        RenameLink(
            ancient = "秣陵",
            intermediate = "建业",
            modern = "南京",
            confidence = 0.85,
        ),
        // 一名多地样本：广陵候选扬州为主，广陵郡东境为次。
        RenameLink(
            ancient = "广陵",
            intermediate = null,
            modern = "扬州",
            confidence = 0.91,
        ),
        RenameLink(
            ancient = "广陵",
            intermediate = null,
            modern = "徐州一带",
            confidence = 0.45,
        ),
    )
}
