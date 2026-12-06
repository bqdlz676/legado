package io.legado.app.core.geo.place.gazetteer

/**
 * 地名词条门面：规范化 → 消歧归并 → 封闭结论，供接线层（阅读页 / 人物卡 / 地图标注）调用。
 *
 * 为什么归 core：本件只做纯计算与回执归类，不读时钟、不读网络、不真写库表；
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 原文空白 / 规范化后为空：落 [GazLookupResult.EmptyName]，原样留痕，不崩。
 * - 规范名唯一命中：落 [GazLookupResult.Hit]；经别名归并命中时 [GazHit.viaAlias] 为 true。
 * - 规范名下两条及以上异地词条：落 [GazLookupResult.Ambiguous]，候选按地区 → id 排序。
 * - 直查与别名表均落空：落 [GazLookupResult.NotFound]，原文留痕。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟；当前预留，供后续汇总回执加盖时间。
 */
object PlaceGazetteer {

    /**
     * 查询主入口：词条快照 + 别名表 + 原文 + 入参时间戳，出封闭结论。
     *
     * @param entries 规范词条快照（只读）。
     * @param aliases 别名归并关系快照（只读）。
     * @param raw 待查地名原文；null 按空名兜底。
     * @param nowMs 调用方传入时间戳；本包不读系统钟，同输入两次结论逐位一致。
     */
    fun query(
        entries: List<GazEntry>,
        aliases: List<GazAlias>,
        raw: String?,
        nowMs: Long,
    ): GazLookupResult {
        // nowMs 预留位：纯计算件当前不产生带时间的回执；保留入参是为了后续扩展时
        // 接线层无需改签名，且本件不因此偷偷调用系统钟。
        @Suppress("UNUSED_PARAMETER")
        val stamp = nowMs
        return GazResolver(entries, aliases).lookup(raw)
    }
}
