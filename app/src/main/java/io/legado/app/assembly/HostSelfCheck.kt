package io.legado.app.assembly

/**
 * 启动后可调用的 host 装配自检。
 *
 * 输出四个口径数字 + 失败清单前 N 条：
 * - [Snapshot.catalogTotal] 目录表登记条数；
 * - [Snapshot.reflectVisible] Host 类可被 JVM 加载（Class.forName 成功）的条数；
 * - [Snapshot.instantiable] Host 能真实构造出实例的条数；
 * - [Snapshot.failures] 失败条目（截断到 [Snapshot.failureLimit]）。
 *
 * 线程约定：[run] 阻塞执行全表反射，调用方须在 IO 线程调用；
 * 任何单包失败都不会中断自检，也不会抛出到调用方。
 */
object HostSelfCheck {

    /** 自检快照。 */
    data class Snapshot(
        val catalogTotal: Int,
        val reflectVisible: Int,
        val instantiable: Int,
        val failureLimit: Int,
        val failures: List<HostRuntime.FailureItem>,
        val androidDependentPackages: List<String>
    )

    /**
     * 跑一次全量自检。
     *
     * @param failureLimit 失败清单保留条数上限，避免长列表撑爆日志/界面。
     * @param shouldStop 中断回调，语义同 [HostRuntime.smokeAll]。
     */
    fun run(
        failureLimit: Int = 20,
        shouldStop: () -> Boolean = { false }
    ): Snapshot {
        val report = HostRuntime.smokeAll(shouldStop = shouldStop)
        val androidPackages = HostRuntime.entries()
            .filter { it.dependsOnAndroid }
            .map { it.pkg }

        return Snapshot(
            catalogTotal = report.total,
            reflectVisible = report.reflectVisible,
            instantiable = report.instantiated,
            failureLimit = failureLimit,
            failures = report.failures.take(failureLimit),
            androidDependentPackages = androidPackages
        )
    }
}
