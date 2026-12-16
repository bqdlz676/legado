package io.legado.app.core.text.glossary

import io.legado.app.core.text.match.TermDictionary

/**
 * 五源词条类别：典故 / 人物 / 地名 / 名物 / 度量。
 *
 * 为什么单列一层：match 引擎的 [TermDictionary.TermKind] 是引擎内部枚举，装配层不直接
 * 向外暴露引擎类型；本枚举对外（扫描结果、缓存签名、预热清单）是稳定口径。[priority]
 * 与 HitMerger 的 kind 优先序对齐：数值越小裁决越优先（典故 > 人物 > 地名 > 名物 > 度量），
 * 跨源同形等长冲突时不再另立一套序。
 */
enum class GlossaryKind(val priority: Int) {

    /** 典故：成语、掌故、诗文出处。 */
    ALLUSION(0),

    /** 人物：历史人物、人物别名、神祇格位。 */
    PERSON(1),

    /** 地名：古今地名、行政区划、世界城市。 */
    PLACE(2),

    /** 名物：兵器、坐骑、寺观、楼阁、乐器、礼器等器物。 */
    ENTITY(3),

    /** 度量：古今单位换算条目。 */
    MEASURE(4);

    /** 映射到引擎内部类别；本层 ENTITY 对应引擎 OBJECT。 */
    fun toTermKind(): TermDictionary.TermKind = when (this) {
        ALLUSION -> TermDictionary.TermKind.ALLUSION
        PERSON -> TermDictionary.TermKind.PERSON
        PLACE -> TermDictionary.TermKind.PLACE
        ENTITY -> TermDictionary.TermKind.OBJECT
        MEASURE -> TermDictionary.TermKind.MEASURE
    }

    companion object {

        /** 引擎命中回映到本层类别；OBJECT 回映为 ENTITY。 */
        fun fromTermKind(kind: TermDictionary.TermKind): GlossaryKind = when (kind) {
            TermDictionary.TermKind.ALLUSION -> ALLUSION
            TermDictionary.TermKind.PERSON -> PERSON
            TermDictionary.TermKind.PLACE -> PLACE
            TermDictionary.TermKind.OBJECT -> ENTITY
            TermDictionary.TermKind.MEASURE -> MEASURE
        }
    }
}
