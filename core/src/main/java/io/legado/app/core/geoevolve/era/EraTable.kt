package io.legado.app.core.geoevolve.era

/**
 * 年号沿革内置样本表：只读快照，仅供夹具 / 演示与解析层默认回退使用。
 *
 * 为什么内置样本而不接全量考订年表：纯计算件不读网络、不读资源文件；真实年号表由
 * 接线层多源汇总后以 [EraReign] 列表传入门面，样本表只覆盖单测与演示所需少量条目。
 * 样本置信度为通行沿革常识下的相对权重，非精确考订值。
 */
object EraTable {

    /** 样本条目清单；登记顺序不参与排序，解析层一律按规则重排。 */
    val SAMPLE: List<EraReign> = listOf(
        EraReign(
            eraName = "建元",
            dynasty = "西汉",
            startYear = -140,
            endYear = -135,
            region = "关中",
        ),
        EraReign(
            eraName = "太和",
            dynasty = "北魏",
            startYear = 477,
            endYear = 499,
            region = "平城 / 洛阳",
        ),
        EraReign(
            eraName = "太和",
            dynasty = "唐",
            startYear = 827,
            endYear = 835,
            region = "长安",
        ),
        EraReign(
            eraName = "建武",
            dynasty = "东汉",
            startYear = 25,
            endYear = 56,
            region = "洛阳",
        ),
        EraReign(
            eraName = "贞观",
            dynasty = "唐",
            startYear = 627,
            endYear = 649,
            region = "长安",
        ),
        EraReign(
            eraName = "建安",
            dynasty = "东汉",
            startYear = 196,
            endYear = 220,
            region = "许县",
        ),
        EraReign(
            eraName = "章武",
            dynasty = "蜀汉",
            startYear = 221,
            endYear = 223,
            region = "成都",
        ),
        // 末年史载存疑：endYear 留空，按开口区间参与归属判定，不臆补末年。
        EraReign(
            eraName = "更始",
            dynasty = "玄汉",
            startYear = 23,
            endYear = null,
            region = "长安",
        ),
    )
}
