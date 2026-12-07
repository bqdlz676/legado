package io.legado.app.core.syncmigrate.rollback

/**
 * 分步逆操作栈中的一步：正向操作标签 + 逆操作说明 + 是否可逆（纯 JVM 不可变）。
 *
 * 为什么可逆性随步骤记录而不是回退时再判断：可逆性是操作本身的属性（写库 / 发请求不可逆，
 * 内存态改动可逆），必须在入栈时定死；回退阶段临时猜会把不可逆操作当成可撤销，造成脏回退。
 * 时间戳由入参 [appliedAtMs] 提供，本件不读系统时钟。
 *
 * @param label 步骤标签；回退定位与只读锁定都用它回源。
 * @param inverse 逆操作说明；供日志 / 对账展示，禁空白。
 * @param reversible 本步是否可逆退；false 时回退到此步必须停并锁只读。
 * @param appliedAtMs 正向操作落地时间戳（毫秒）；不得为负。
 */
data class RollbackStep(
    val label: String,
    val inverse: String,
    val reversible: Boolean,
    val appliedAtMs: Long,
) {
    init {
        require(label.isNotBlank()) { "RollbackStep.label 禁空白: [$label]" }
        require(inverse.isNotBlank()) { "RollbackStep.inverse 禁空白: [$inverse]" }
        require(appliedAtMs >= 0L) { "步骤时间戳不得为负: $appliedAtMs" }
    }
}
