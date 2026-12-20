package io.legado.app.ui.map.crossing.engine

import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 战役 JSON 来源注入口（纯 JVM）。
 *
 * 为什么接口注入：引擎层不引 Android Context / assets；资产读取（assets、文件、网络等）
 * 在壳层完成，本层只按 key 取字符串，换数据源时仓库实现不动。返回 null 表示缺资产。
 */
fun interface CampaignJsonSource {
    fun read(key: String): String?
}

/**
 * 活栈战役装配仓库（纯 JVM，GOTY 单 1）。
 *
 * 职责：按战役 key 经注入的 [CampaignJsonSource] 取 JSON 字符串，复用
 * [CampaignController.load] 既有的解析 + 装配兜底链产出控制器；缺资产 / 坏 JSON /
 * 空 armies 全部走降级战场，异常不抛到 UI。
 *
 * 不缓存控制器：同一 key 每次 [load] 都重新装配独立实例，避免两次装配共享运行态串态；
 * 仓库自身只持有来源，不存战役状态。既有 [CampaignController.demo] 兜底口径不改。
 */
class CampaignRepository(
    private val source: CampaignJsonSource,
) {

    /**
     * 端口读取故障台账：读取层抛错（文件缺失、解码异常等）按缺资产降级，不把异常穿透到壳层；
     * 异常类别（异常类名）记入本表供排查静默缺件，不再空吞。仅诊断用，不参与装配判定。
     * 队列无锁追加，适配后台线程并发读取；快照 getter 另成新表，不把内部队列引用泄给调用方。
     */
    private val portFaults = ConcurrentLinkedQueue<String>()

    /** 端口读取故障台账只读副本；空表 = 本次仓库通路无读取异常。 */
    fun portDiagnostics(): List<String> = portFaults.toList()

    /**
     * 按 [key] 装配控制器。读取、解析、装配任一环节失败均由 [CampaignController.load]
     * 兜底为降级战场（definition.degraded 为 true，warning 文案可读）；本方法不向调用方抛异常。
     *
     * @param ownSideId 己方阵营 id；缺省由控制器按军队 / 阵营表首项兜底，口径与
     * [CampaignController.load] 既有参数一致。
     */
    fun load(key: String, ownSideId: String? = null): CampaignController {
        val json = try {
            source.read(key)
        } catch (t: Throwable) {
            // 读取层抛错按缺资产降级；异常类别留痕进台账，不把异常穿透到壳层。
            portFaults.add("读取战役「$key」失败：${t.javaClass.simpleName}")
            null
        }
        return CampaignController.load(json, ownSideId = ownSideId)
    }
}
