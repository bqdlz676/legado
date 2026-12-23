package io.legado.app.core.geo.place.ancient

/**
 * 古名 → 今名内置候选样本表：只读快照，仅供夹具 / 演示与解析层默认回退使用。
 *
 * 为什么内置样本而不接全量考订库：纯计算件不读网络、不读资源文件；真实沿革表由
 * 接线层多源汇总后以 [AncientRecord] 列表传入门面，样本表只覆盖单测与演示所需少量条目。
 * 样本置信度为通行沿革常识下的相对权重，非精确考订值。
 */
object AncientTable {

    /** 样本条目清单；顺序不参与排序，解析层一律按置信度重排。 */
    val SAMPLE: List<AncientRecord> = listOf(
        AncientRecord(
            ancientName = "长安",
            candidates = listOf(
                AncientCandidate("西安", 0.95, "汉唐长安城，即今陕西西安城区；样本条目。"),
                AncientCandidate("西安长安区", 0.55, "今西安市辖长安区，旧长安县辖境；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "金陵",
            candidates = listOf(
                AncientCandidate("南京", 0.92, "唐时金陵称呼沿用至今江苏南京一带；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "建邺",
            candidates = listOf(
                AncientCandidate("南京", 0.85, "三国吴都城建邺，即今南京城区；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "建康",
            candidates = listOf(
                AncientCandidate("南京", 0.88, "东晋南朝都城建康，即今南京城区；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "会稽",
            candidates = listOf(
                AncientCandidate("绍兴", 0.87, "东汉会稽郡徙治山阴，即今浙江绍兴城区；样本条目。"),
                AncientCandidate("嵊州", 0.50, "旧会稽郡东境，今浙江嵊州一带；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "北平",
            candidates = listOf(
                AncientCandidate("北京", 0.93, "明洪武至建文、民国两度称北平，即今北京；样本条目。"),
            ),
        ),
        AncientRecord(
            ancientName = "洛阳",
            candidates = listOf(
                AncientCandidate("洛阳", 0.90, "东周 / 汉魏洛阳城，即今河南洛阳城区；样本条目。"),
            ),
        ),
    )
}
