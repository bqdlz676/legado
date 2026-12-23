package io.legado.app.core.port.impl.noop

import io.legado.app.core.port.ArtifactHit
import io.legado.app.core.port.ArtifactQueryPort
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult

/**
 * 名物查询端口的空实现（noop 档）。
 *
 * 为什么需要它：编排器官在装配期 / 测试期可能尚未接真实数据源，需要一个「绝不返回 `null`、
 * 绝不抛 `NotImplementedError`、绝不触网触库」的占位实现；消费方按封闭分型走未就绪分支即可，
 * 不会拿到裸空指针或未实现异常穿透。
 *
 * 边界口径：数据源恒报未就绪；查询一律落 [ArtifactQueryResult.Unavailable] 封闭分型，
 * reason 为非空说明串；不持有任何条目快照、不做关键字比对。纯 JVM，不碰 IO / 时钟 / 随机。
 */
class NoopArtifactQueryPort : ArtifactQueryPort {

    /** 空实现无数据源：恒 `false`，消费方据此走待补数据分支。 */
    override fun isDataSourceReady(): Boolean = false

    /**
     * 查询收口为 [ArtifactQueryResult.Unavailable]；请求原文不改写、不抛异常。
     * 返回值永不为 `null`，失败原因全部落在分型里。
     */
    override fun query(request: ArtifactQueryRequest): ArtifactQueryResult =
        ArtifactQueryResult.Unavailable(
            reason = "noop: 名物查询端口未接实现，无数据源可用",
        )

    companion object {
        /** 空命中清单常量：供 noop 档 / 测试断言「空列表」口径复用，避免各处手写 emptyList。 */
        val EMPTY_HITS: List<ArtifactHit> = emptyList()
    }
}
