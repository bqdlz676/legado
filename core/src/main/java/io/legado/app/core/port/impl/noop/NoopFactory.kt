package io.legado.app.core.port.impl.noop

import io.legado.app.core.port.ArtifactQueryPort
import io.legado.app.core.port.FetchPort
import io.legado.app.core.port.VisionPort

/**
 * noop 档工厂：按端口类型取对应的空实现。
 *
 * 为什么单列工厂而不是让消费方各自 `new`：三档实现接线时，占位件的选取口径必须集中在一处，
 * 后续若 noop 档需要统一加留痕 / 计数，只改本件即可；工厂方法按端口接口类型签名，编译期
 * 就锁死取错实现的可能。
 *
 * 边界口径：每次调用返回全新实例（no-op 件无共享状态，互不影响）；工厂本身不持有端口、
 * 不缓存实例。纯 JVM，零平台依赖。
 */
object NoopFactory {

    /** 取名物查询端口空实现。 */
    fun artifactQuery(): ArtifactQueryPort = NoopArtifactQueryPort()

    /** 取网络抓取端口空实现。 */
    fun fetch(): FetchPort = NoopFetchPort()

    /** 取通视查询端口空实现。 */
    fun vision(): VisionPort = NoopVisionPort()
}
