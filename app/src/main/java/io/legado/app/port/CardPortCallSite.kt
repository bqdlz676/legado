package io.legado.app.port

/**
 * [CardPort] 调用方改造点登记（FU-202 / FU-255）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 InkCard 换成认 [CardPort] 接口」；R3 约束：
 * 本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：改造后调用方目录
 * grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rln "InkCard(" app/src/main --include=*.kt`，
 * 仅命中实现件自身 `ui/components/InkCard.kt`，无外部调用点；[sites] 暂为空表，
 * 待发现页 / 列表卡片接入既有 InkCard 后回填，不在本单虚构调用点。
 */
object CardPortCallSite {

    /** 一处待改造调用点。 */
    data class CallSite(val file: String, val entry: String)

    /** 既有 InkCard 外部调用点清单；当前为空（无外部命中）。 */
    val sites: List<CallSite> = emptyList()
}
