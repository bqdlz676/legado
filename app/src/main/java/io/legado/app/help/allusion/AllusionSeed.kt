package io.legado.app.help.allusion

/**
 * 模块 D4 · 内置种子典故（少量、逐条有公版出处，先跑通；不灌无来路的海量词表）。
 *
 * 收录原则（规格 §升格段「宁可 5000 条有出处，不要 9 万条没来路」）：
 * - 词目 2~4 字，全部能在公版典籍或公版传世诗文中找到本事；
 * - 本事叙述与白话释义为本模块改写，已在 source 末尾以 [AllusionSource.LOCAL_GLOSS] 标明，
 *   不冒充古人原文；
 * - 四字成语若是后世对古籍本事的概括，detail 中如实说明，不在出处里伪托原文；
 * - 后续外部公版资产接入时，走 [AllusionDict] 的注册扩展点，不改动本种子表。
 *
 * 条目按出处分块置于同包文件：[buildAllusionSeedRecords] / [buildAllusionSeedPhilosophy] /
 * [buildAllusionSeedHistory] / [buildAllusionSeedLiterature]；本对象仅保留汇总门面。
 */
internal object AllusionSeed {

    val entries: List<AllusionEntry> = buildList {
        addAll(buildAllusionSeedRecords())
        addAll(buildAllusionSeedPhilosophy())
        addAll(buildAllusionSeedHistory())
        addAll(buildAllusionSeedLiterature())
    }
}
