package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 契约名落地：切片-27 §4.6.3 / §4.6.1 要求帧快照只增 `cosmo: CosmoFrame? = null`，
 * 而本仓既有实现体叫 [CosmoState]（纯 JVM 契约产物，S1 已交付）。
 *
 * 为什么用 typealias 而不是改名或新建数据类：
 * - 改名要动 S1 全部产物的引用面，等于为了一个名字重写已验收的内核；
 * - 新建 `data class CosmoFrame` 会造出第二份同构状态，两处各自派生就成了双表双轨，
 *   而切片-27 明令“唯一映射源、禁双表双轨”。
 * typealias 让契约名与实现名同时成立，零运行期成本、零复制、不碰字段顺序与默认值。
 */
typealias CosmoFrame = CosmoState
