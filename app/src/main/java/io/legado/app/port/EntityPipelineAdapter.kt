package io.legado.app.port

import io.legado.app.core.port.EntityContext
import io.legado.app.core.port.EntityHit
import io.legado.app.core.port.EntityHitKind
import io.legado.app.core.port.EntityPipeline
import io.legado.app.core.provider.EntityProvider
import io.legado.app.core.provider.entity.EntityIndex
import io.legado.app.core.provider.measure.MeasureProvider
import io.legado.app.core.provider.relation.PersonRelationProvider

/**
 * [EntityPipeline] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做 D1~D4 既有 Provider 的编排与结果合并，不重写任何被调识别 / 消歧逻辑
 * （R3）。被调件锚点（开写前 grep 命中的真实件）：
 *  - `core/src/main/java/io/legado/app/core/provider/EntityProvider.kt:10`
 *    `interface EntityProvider {` —— 名物按名查询缝。
 *  - `core/src/main/java/io/legado/app/core/provider/entity/EntityIndex.kt:46`
 *    `fun scan(text: String): List<Hit>` —— AC 自动机整文扫描。
 *  - `core/src/main/java/io/legado/app/core/provider/relation/PersonRelationProvider.kt:72`
 *    `interface PersonRelationProvider {` —— 人物关系边查询缝。
 *  - `core/src/main/java/io/legado/app/core/provider/measure/MeasureProvider.kt:13`
 *    `interface MeasureProvider {` —— 度量衡条目查询缝。
 *
 * 降级口径：任一 Provider 未登记即跳过该类别，其余类别照常收录；全部缺失返回空清单，
 * 不抛异常穿透（C3 留空态，不崩）。
 */
class EntityPipelineAdapter(
    private val entityProvider: EntityProvider? = null,
    private val entityIndex: EntityIndex? = null,
    private val relationProvider: PersonRelationProvider? = null,
    private val measureProvider: MeasureProvider? = null,
) : EntityPipeline {

    override fun detect(text: String, ctx: EntityContext): List<EntityHit> {
        if (text.isEmpty()) return emptyList()
        val hits = ArrayList<EntityHit>()

        // TODO(FU-101): D1~D4 整文扫描挂钩——待其余三类 Provider 暴露整文扫描入口后接入；
        // 现状 EntityIndex.scan 已可整文命中（EntityIndex.kt:46），先把名物类别并入结果；
        // 人物 / 关系 / 度量三类目前仅有按名查询缝，编排层逐条补录的位置先留空。
        entityIndex?.let { index ->
            index.scan(text).forEach { hit ->
                hits += EntityHit(
                    kind = EntityHitKind.ARTIFACT,
                    start = hit.start,
                    end = hit.end,
                    confidence = 1.0,
                )
            }
        }
        entityProvider?.let { /* TODO(FU-101): 名物按名查询结果并入编排清单。 */ }
        relationProvider?.let { /* TODO(FU-101): 人物关系边命中补录为 PERSON 命中。 */ }
        measureProvider?.let { /* TODO(FU-101): 度量 / 货币条目命中补录为 TERM 命中。 */ }

        return hits
    }
}
