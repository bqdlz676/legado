package io.legado.app.help.artifact.provider

import io.legado.app.constant.AppLog
import io.legado.app.help.artifact.ArtifactCategory
import io.legado.app.help.artifact.ArtifactFallback
import io.legado.app.help.artifact.ArtifactRoute
import io.legado.app.help.artifact.EntityProvider
import io.legado.app.help.artifact.FallbackState
import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.artifact.policy.ArtifactLoadStrategy
import io.legado.app.help.artifact.registry.ArtifactRegistration
import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.contract.BubbleContent
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

/**
 * D16 通用 [EntityProvider] 注册表路由实现（本片第 2 片：十八类注册 + 路由 + 懒加载 + 种子）。
 *
 * 职责链（每一步都有兜底，绝不抛异常到 UI、绝不返回 null）：
 *  1. 注册表路由：type / id 经 [ArtifactRegistry.byType] 反查登记；查不到 → 「未收录」气泡。
 *  2. 双轨隔离：既有槽类别（人物 / 地名）由 D2 / D3 原 Provider 承接，本实现只回兜底壳，
 *     不对其二次出气泡（09:31 不重构不双轨）。
 *  3. 懒加载：按 [ArtifactLoadStrategy] 命中才 load；策略可空（内存种子视为已驻留）。
 *  4. 条目读取：[ArtifactSeedSource] 取本类条目；表缺失 / 资产损坏 / 查不到 → 「未收录」气泡。
 *  5. 同名消歧：多条同名取首条并标疑似，候选裸串进 [BubbleContent.candidates] 交 Sheet 点选。
 *  6. 最小共同气泡字段：壳内只放名称 + 一句话；完整释义走详情 Sheet（09:73）。
 *
 * 跳转挂点（本片只挂数据与 Action，不接 UI）：
 *  - 命中条目带 [Action.OpenArtifact]（详情 Sheet 一级跳转）；
 *  - 条目 [ArtifactEntry.relatedPlaceId] 非空时挂 [Action.OpenMap]（详情 → 有地名再定位的二级跳转）；
 *  - 按钮渲染、Sheet 展开归后续 UI 片。
 *
 * 纯 JVM：不 import Android / Compose 类型；anchor 在此片仅透传，年代锚过滤归后续消歧链。
 *
 * @param seedSource  条目读取源；默认内存种子表，全量数据片替换注入。
 * @param loadStrategy 懒加载策略；null 时视为种子已驻留，不触发加载。
 */
class RegistryEntityProvider(
    private val seedSource: ArtifactSeedSource = InMemoryArtifactSeedSource,
    private val loadStrategy: ArtifactLoadStrategy? = null,
) : EntityProvider {

    /**
     * 按登记 id 缓存的 AC 索引槽：同时持有词表引用与索引。
     * 词表引用变更（reload / update 返回新列表）→ 引用不等即丢弃旧索引重建，不许沿用旧索引。
     */
    private class IndexSlot(val entries: List<ArtifactEntry>, val index: ArtifactAcIndex)

    /**
     * 索引缓存：为什么用 [ConcurrentHashMap]——查询可能在 Default 调度并发触发，普通 mutableMapOf
     * 读写有竞态；分段锁粒度小，不引入主线程粗锁争用。
     */
    private val indexCache = ConcurrentHashMap<String, IndexSlot>()

    /**
     * 懒构建：首次按类查询时从已加载词表建一次 AC 索引；词表引用相同则复用，引用不同则重建。
     * 为什么按引用比对：种子源重载 / 更新后返回新列表，引用变化即可识别旧索引失效；
     * 既有内存种子表每次返回同一列表引用，索引稳定复用。
     */
    private fun indexFor(registrationId: String, entries: List<ArtifactEntry>): ArtifactAcIndex {
        val cached = indexCache[registrationId]
        if (cached != null && cached.entries === entries) return cached.index
        val index = ArtifactAcIndex(entries)
        indexCache[registrationId] = IndexSlot(entries, index)
        return index
    }

    override fun query(name: String, type: String, anchor: Any?): BubbleContent {
        val clean = name.trim()
        if (clean.isEmpty()) {
            return ArtifactFallback.notFound("", null, FallbackState.NO_DATA).content
        }

        // 路由：注册表缺类（未知 type / 未知 id）→ 未收录兜底，不落到别的类别。
        val registration = ArtifactRegistry.byType(type)
            ?: return ArtifactFallback.notFound(clean, null, FallbackState.NO_DATA).content

        // 双轨隔离：既有槽类别不走本通用 Provider，兜底壳由适配层识别后交原槽。
        if (registration.route == ArtifactRoute.EXISTING_SLOT) {
            return ArtifactFallback.notFound(clean, registration.category, FallbackState.NO_DATA).content
        }

        // 同类并查：同一 ArtifactCategory 下可能有多条登记（如 food 的 wine / dish 两条）。
        // 为什么必须并查：适配层只按 slot.schemaType 传代表 type，若只查首条登记，
        // 同类别第二条永远点不到（静默缺口，名食 4 条曾因此不可达）。
        // 为什么按 category 而不按表名：artifact 表下名剑/名马/名琴/名鼎分属四类，
        // 按表名并查会把类别串掉。
        val registrations = buildList {
            add(registration)
            registration.category?.let { category ->
                addAll(
                    ArtifactRegistry.entityRegistrations.filter {
                        it.category == category && it.id != registration.id
                    },
                )
            }
        }

        val matched = mutableListOf<Pair<ArtifactRegistration, ArtifactEntry>>()
        // 同类并查跨登记去重：同一条目挂在多条登记下时只算一次，候选与首条取首不重复计数。
        val matchedEntryIds = HashSet<String>()
        for (reg in registrations) {
            // 懒加载：命中才 load；策略缺失视为已驻留；加载异常不阻断查询链路。
            reg.category?.let { category ->
                try {
                    if (loadStrategy != null && !loadStrategy.isLoaded(category)) {
                        loadStrategy.loadIfNeeded(category)
                    }
                } catch (e: CancellationException) {
                    // 协程取消必须原样上抛：吞掉会让后台取消失效。
                    throw e
                } catch (e: Throwable) {
                    AppLog.put("名物懒加载失败 $category：${e.localizedMessage}", e)
                }
            }

            // 条目读取：表缺失 / 资产损坏 / 解析异常统一退为空列表 → 该类下面继续找，不中断并查。
            val entries = try {
                seedSource.entriesFor(reg.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLog.put("名物条目读取失败 ${reg.id}：${e.localizedMessage}", e)
                emptyList()
            }
            if (entries.isEmpty()) continue

            // 内部检索替换为 AC 索引整串相等匹配；口径与旧线性 filter 一致（主名相等或别名整词相等），
            // 候选顺序保持种子序；全文最长匹配扫描能力见 [ArtifactAcIndex.scanLongest]，供后续索引片使用。
            indexFor(reg.id, entries).exactMatches(clean).forEach { entry ->
                if (matchedEntryIds.add(entry.id)) matched += reg to entry
            }
        }
        if (matched.isEmpty()) {
            return ArtifactFallback.notFound(clean, registration.category, FallbackState.NO_DATA).content
        }

        val (owner, first) = matched.first()
        val suspected = matched.size > 1
        val candidates = matched.map { candidateLabel(it.second) }
        return buildContent(owner, first, candidates, suspected)
    }

    /**
     * 按注册 id 直查（索引页 / 搜索入口用）；未登记 id 走未收录兜底，不抛异常。
     */
    fun queryByRegistration(name: String, registrationId: String, anchor: Any?): BubbleContent {
        val registration = ArtifactRegistry.byId(registrationId)
            ?: return ArtifactFallback.notFound(name.trim(), null, FallbackState.NO_DATA).content
        return query(name, registration.schemaType ?: registration.id, anchor)
    }

    /** 候选裸串：主名 + 别名出处线索；详情点选归半屏 Sheet。 */
    private fun candidateLabel(entry: ArtifactEntry): String {
        val aliasHint = entry.aliases.firstOrNull()?.let { "（别名 $it）" } ?: ""
        return "${entry.name}$aliasHint"
    }

    /** 组装最小共同气泡；动作挂点顺序：先详情 OpenArtifact，后地名 OpenMap。 */
    private fun buildContent(
        registration: ArtifactRegistration,
        entry: ArtifactEntry,
        candidates: List<String>,
        suspected: Boolean,
    ): BubbleContent {
        val actions = mutableListOf<Action>()
        // 一级跳转挂点：名物详情 Sheet。既有十七类保持原口径（注册代表 type，缺省回落条目 type）；
        // deity 条目自身 type 是四体系 wire（state_cult/myth/taoist/folk），不用于动作类别，动作类别固定 "deity"。
        val actionType = if (registration.id == "deity") "deity" else (registration.schemaType ?: entry.type)
        actions.add(Action.OpenArtifact(entry.id, actionType))
        // 二级跳转挂点：有关联地名才挂地图；无地名不造占位地图按钮。
        entry.relatedPlaceId?.let { placeId ->
            actions.add(Action.OpenMap(placeId))
        }

        // 气泡 body 不得为空：C/D 骨架条目 body 留空待回源，兜底到 headline，再兜底到条目名；detail 允许空（不点 Sheet 无内容）。
        val fallbackBody = entry.body.ifBlank { entry.headline.ifBlank { entry.name } }
        val body = if (suspected) {
            "$fallbackBody（同名多条，取首条，疑似待核）"
        } else {
            fallbackBody
        }

        return BubbleContent(
            kind = registration.fallbackKind,
            token = entry.name,
            phonetic = null,
            headline = entry.headline.ifBlank { entry.name },
            body = body,
            detail = entry.detail,
            actions = actions,
            candidates = candidates,
            source = entry.source,
        )
    }

    /** 供装配层回读条目归属类别（接线 / 索引页分组用）；未登记返回 null。 */
    fun categoryOf(type: String): ArtifactCategory? =
        ArtifactRegistry.byType(type)?.category
}
