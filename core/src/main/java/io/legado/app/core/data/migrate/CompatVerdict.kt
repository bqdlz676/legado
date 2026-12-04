package io.legado.app.core.data.migrate

/**
 * 一条迁移链步骤：[from] 版本 → [to] 版本；链内相邻步骤首尾相接，次序由注册表装配保证。
 *
 * 为什么链步骤独立成数据类：判定层（[SchemaGate]）只给出"能不能读 / 走哪几步"，
 * 执行层（[Migrators.applyChain]）按同一批步骤落地，两侧共用同一链路描述，不各画一张图。
 */
data class MigrationStep(
    val from: SchemaVersion,
    val to: SchemaVersion,
)

/**
 * 兼容判定封闭结论：四态互斥，消费方一眼看出当前内核能不能读这份数据。
 *
 * 口径：
 * - [Compatible] 数据 schema 不高于内核，现状直读；
 * - [UpgradeCore] 包的最低内核要求高于本机内核，数据本身可能可读，但须先升级 App；
 * - [Migrate] 数据 schema 高于内核，但注册表有可达迁移链，经迁移后可读；
 * - [Reject] 版本不可判 / 高于内核且无迁移链，本内核不得试读，避免按新列静默读错。
 */
sealed interface CompatVerdict {

    /** 现状直读：数据 schema ≤ 内核版本，无需迁移、无需升级。 */
    object Compatible : CompatVerdict

    /**
     * 须先升级内核：[need] 为包登记的最低内核版本，[have] 为本机内核版本。
     * 迁移链解决不了内核自身能力缺口，故与 [Migrate] 分态。
     */
    data class UpgradeCore(
        val need: SchemaVersion,
        val have: SchemaVersion,
    ) : CompatVerdict

    /**
     * 可迁移可读：[chain] 为自本机内核版本起步、逐段升到数据 schema 的步骤链，
     * 顺序即执行顺序；链为空不应落本态（无链归 [Reject]）。
     */
    data class Migrate(
        val chain: List<MigrationStep>,
    ) : CompatVerdict

    /**
     * 拒收：[reason] 为人读原因，进降级日志与体检留痕；本内核不试读该份数据。
     */
    data class Reject(
        val reason: String,
    ) : CompatVerdict
}
