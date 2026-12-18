package io.legado.app.help.bubble

import io.legado.app.constant.AppLog
import io.legado.app.help.artifact.ArtifactCategory
import io.legado.app.help.artifact.ArtifactFallback
import io.legado.app.help.artifact.ArtifactFallbackResult
import io.legado.app.help.artifact.ArtifactSlots
import io.legado.app.help.artifact.EmptyEntityProvider
import io.legado.app.help.artifact.EntityProvider
import io.legado.app.help.artifact.FallbackState
import io.legado.app.help.bubble.contract.MISSING_SOURCE
import io.legado.app.help.chrono.ContextAnchor
import java.util.LinkedHashMap
import kotlinx.coroutines.CancellationException

/**
 * D16 通用名物 → 既有 [BubbleProvider] 链的适配层（P06 接线）。
 *
 * 职责边界（09:31 / 选型 §3.6）：
 *  - 只遍历 [ArtifactSlots.entitySlots] 登记的 EntityProvider 类别；人物 / 地名 / 典故
 *  由既有槽位承接，本适配层不重复查询，杜绝同一段落出两个气泡。
 *  - [EntityProvider.query] 契约返回非空完整气泡；既有链靠 null 触发优先级下钻。适配层把
 *  B25 兜底壳（source=[MISSING_SOURCE]）识别为未命中并返回 null 交下一层；真实命中才映射回
 *  既有 [BubbleContent]。
 *  - 本层过滤是**早退优化（双保险之一）**：[SlotArbitrator] 仲裁器侧另有一道同源来源门禁
 *  （`isGenuineHit`），即使本适配层过滤被改动 / 穿透，兜底壳也进不了仲裁结果；裁决规则
 *  单源在仲裁器，此处不复制第二份来源判断。
 *  - 任何一路异常在内部 try/catch 兜住（协程取消异常除外，原样上抛），不抛进 Resolver；
 *  未接数据时走 [EmptyEntityProvider] 的 B25 五态兜底，不留空白态、不崩溃。
 *
 * 纯 JVM：不 import Android / Compose 类型；anchor 透传给 EntityProvider，年代过滤归后续真实实现。
 *
 * @param entity 通用名物查询入口；默认空数据实现，真实数据表组装单替换注入。
 */
class ArtifactBubbleProvider(
    private val entity: EntityProvider = EmptyEntityProvider(),
) : BubbleProvider {

    /**
     * 同锚点同输入轻缓存：键 = 清洗后词 + 锚点年 + 锚点状态；只在同一锚点 / 同一输入下复用，
     * 跨年代 / 跨章节不串。条数封顶（[QUERY_CACHE_MAX]），LRU 淘汰；词表重载失效由上层
     * Resolver / Controller 缓存口径收口，本层不做引用失效追踪。
     */
    private val queryCache = object : LinkedHashMap<String, BubbleContent?>(QUERY_CACHE_MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BubbleContent?>?): Boolean =
            size > QUERY_CACHE_MAX
    }

    override fun query(token: String, anchor: ContextAnchor): BubbleContent? {
        val clean = BubbleSupport.cleanToken(token)
        if (clean.isEmpty()) return null

        val cacheKey = "$clean${ANCHOR_SEP}${anchor.getYear()}${ANCHOR_SEP}${anchor.state}"
        synchronized(queryCache) { queryCache[cacheKey]?.let { return it } }

        val result = resolveSlots(clean, anchor)

        synchronized(queryCache) { queryCache[cacheKey] = result }
        return result
    }

    /** 只遍历登记表里路由到 EntityProvider 的类别；既有槽承接的三类不在此重复查（防双轨）。 */
    private fun resolveSlots(clean: String, anchor: ContextAnchor): BubbleContent? {
        for (slot in ArtifactSlots.entitySlots) {
            val result = try {
                entity.query(clean, slot.schemaType ?: "", anchor)
            } catch (e: CancellationException) {
                // 协程取消必须原样上抛：吞掉会让后台取消失效。
                throw e
            } catch (e: Throwable) {
                // 其余异常按既有口径下钻 null；记一条日志便于回溯坏数据，正常路径不刷日志。
                AppLog.put("名物槽查询失败 $clean：${e.localizedMessage}", e)
                null
            } ?: continue

            // 兜底壳（未命中 / 超时 / 离线 / 缺年份 / 消歧失败）不是真实命中：返回 null 下钻，
            // 原始兜底态与分流文案仍可经 [fallbackResult] 从结果壳回读，不丢状态。
            // 早退优化：此处挡掉壳可省去后续 toLegacy 映射；仲裁器 SlotArbitrator 另有同源门禁兜底。
            if (result.source == MISSING_SOURCE) continue
            return toLegacy(result)
        }
        return null
    }

    override fun hitAt(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? {
        if (pos !in paragraph.indices) return null
        // 名物专名多为 2~5 字（龙泉剑 / 赤兔马 / 白马寺 / 滕王阁 …），长词优先窗口与人物 / 地名槽同口径。
        for (span in BubbleSupport.windows(paragraph, pos, ENTITY_MAX_LEN)) {
            if (span.length < 2) continue
            query(span.token, anchor)?.let { return it }
        }
        return null
    }

    /**
     * B25 五态兜底直达入口：装配层 / 后续详情页按类别取兜底结果壳，回读 [ArtifactFallbackResult.state]
     * 与 [ArtifactFallbackResult.fallbackMessage] 分流文案。五态经同一结果壳回读，不另立第二状态源。
     */
    fun fallbackResult(name: String, category: ArtifactCategory, state: FallbackState): ArtifactFallbackResult =
        ArtifactFallback.notFound(name, category, state)

    /**
     * 冻结契约气泡 → 既有链气泡映射。Q-584 收束后两侧 `Action` 已是同一 sealed 层级，
     * 动作原样透传，不再做类型收敛；`OpenArtifact` 已由阅读页分发层接通名物图鉴宿主
     * `ArtifactDetailActivity`，chip 启用 / 置灰由分发层 `canDispatch` 判定，
     * 适配层不丢弃动作，也不复制路由与 Intent 装配逻辑。
     */
    internal fun toLegacy(content: io.legado.app.help.bubble.contract.BubbleContent): BubbleContent {
        return BubbleContent(
            kind = content.kind.wire,
            token = content.token,
            phonetic = content.phonetic,
            headline = content.headline,
            body = content.body,
            detail = content.detail,
            actions = content.actions,
            candidates = content.candidates.map { BubbleCandidate(query = it, display = it) },
            source = content.source,
        )
    }

    private companion object {
        /** 名物专名查询窗口上限（2~5 字，对齐人物 / 地名槽词长口径）。 */
        const val ENTITY_MAX_LEN = 5

        /** 同锚点同输入轻缓存条数：够一章反复点按；不跨锚点复用。 */
        const val QUERY_CACHE_MAX = 32

        /** 缓存键分段符（单元分隔符）：避免词 / 年 / 状态拼接后歧义碰撞。 */
        const val ANCHOR_SEP = "\u001F"
    }
}
