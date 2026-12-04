package io.legado.app.core.bootstrap

/**
 * 装配静态自检：同一资产源下最低保障域是否全部接上。
 *
 * 为什么独立成件：启动链只负责接线，「接没接齐」是另一条判定口径；自检件可被 UI 体检页、
 * 云端 CI 与单测复用，判定规则不藏在启动器私有逻辑里。
 */
object CoreBootstrapCheck {

    /**
     * 自检结论。
     *
     * @param ok 最低保障域全部非 null 为 true；缺一个即 false
     * @param missing 缺失的保障域标识清单，按 [CoreWiringTable.MINIMAL_GUARD] 顺序点名
     */
    data class CheckResult(
        val ok: Boolean,
        val missing: List<String>,
    ) {
        /** 缺失域为空的可读说明；供体检页直接回显。 */
        val summary: String
            get() = if (ok) "最低保障域全部接上" else "保障域缺失：${missing.joinToString("、")}"
    }

    /**
     * 逐域核对保障清单：门面对应字段为 null 即记为缺失。
     *
     * 核对口径只看字段是否在场，不复查域内部数据是否为空表——空表兜底由各内核
     * 降级口径负责，本件只判「器官接没接上」。
     */
    fun check(report: BootReport, services: CoreServices): CheckResult {
        val missing = CoreWiringTable.MINIMAL_GUARD.filter { domain ->
            services.fieldOf(domain) == null
        }
        return CheckResult(ok = missing.isEmpty(), missing = missing)
    }
}
