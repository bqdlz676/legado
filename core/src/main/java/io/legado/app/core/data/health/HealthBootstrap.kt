package io.legado.app.core.data.health

/**
 * 内核启动接线：进程内持有默认体检入口，启动路径登记一次并跑首轮体检。
 *
 * 为什么需要引导件：core 器官不互相 new 单例；本件是体检能力在内核初始化路径上的
 * 登记点。接线层启动时调 [boot]，后续「重新体检」直接拿 [entry] 触发，不必再持有探针。
 * 幂等：重复 boot 不重复装配既有实例，只补跑一轮刷新；未启动时 [entry] 为 null。
 */
object HealthBootstrap {

    /** 已登记入口；volatile 收口跨线程可见性，装配期一次性写入。 */
    @Volatile
    private var entry: HealthEntry? = null

    /** 登记外部构造的入口；已登记则沿用既有实例，不覆盖后装实例。 */
    fun register(candidate: HealthEntry) {
        if (entry == null) entry = candidate
    }

    /**
     * 启动装配：缺实例则经探针新建，随即跑首轮体检并回传入参可用入口。
     *
     * @param probe 体检探针（解析接缝 + 资产源）；生产由接线层接平台 Provider。
     */
    fun boot(probe: DataHealthProbe): HealthEntry {
        val current = entry ?: HealthEntry.create(probe).also { entry = it }
        current.refresh()
        return current
    }

    /** 取已登记入口；未启动返回 null，消费方不得假定入口在场。 */
    fun entry(): HealthEntry? = entry
}
