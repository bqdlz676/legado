package io.legado.app.core.data.migrate

/**
 * 装配兼容闸：本机内核版本、数据清单 schema、包最低内核要求三方对齐，给出可读与否的封闭结论。
 *
 * 为什么放在 core/data/migrate 而不是 pack 层：判定同时吃清单 schema（source 层口径）与
 * 片级 minCoreVersion（pack 层口径），归数据迁移中立层；source / pack 两侧都不改，只把
 * 各自已带的版本串交进来。本件不读资产、不写盘，结论交后置接线层去提示或放行。
 *
 * 判定次序（先硬缺口、后可迁移差）：
 * ① 内核版本或数据 schema 解析非法 → [CompatVerdict.Reject]，不拿脏版本号去查链；
 * ② 包 minCoreVersion 高于本机内核 → [CompatVerdict.UpgradeCore]；内核能力缺口迁移补不上；
 * ③ 数据 schema ≤ 内核 → [CompatVerdict.Compatible]（新内核读旧数据向下兼容）；
 * ④ 数据 schema 高于内核：注册表有可达链 → [CompatVerdict.Migrate]，无链 → [CompatVerdict.Reject]。
 */
class SchemaGate(
    private val migrators: Migrators = Migrators.DEFAULT,
) {

    /**
     * 三方版本判定入口；版本实参吃字符串、整数或 JSON 落法数值，脏输入由 [SchemaVersion.parse]
     * 收口，本件不抛运行时异常。
     *
     * @param coreVersion 本机内核版本。
     * @param dataSchema 数据清单根登记的 schema 版本。
     * @param packMinCore 片级登记的最低内核版本；空串 / 非法视为历史包未登记，跳过该闸。
     */
    fun judge(
        coreVersion: Any?,
        dataSchema: Any?,
        packMinCore: Any?,
    ): CompatVerdict {
        val core = SchemaVersion.parse(coreVersion)
        val data = SchemaVersion.parse(dataSchema)
        val minCore = SchemaVersion.parse(packMinCore)

        if (!core.valid) {
            return CompatVerdict.Reject("内核版本号非法，无法判定兼容")
        }
        if (!data.valid) {
            return CompatVerdict.Reject("数据清单 schema 版本非法（${data.canonical}），本内核不试读")
        }

        // ② 包最低内核要求优先于数据 schema 比对：内核太旧时，迁移链也无从落地。
        if (minCore.valid && minCore > core) {
            return CompatVerdict.UpgradeCore(need = minCore, have = core)
        }

        return when {
            data <= core -> CompatVerdict.Compatible
            else -> {
                val chain = migrators.chain(core, data)
                if (chain.isEmpty()) {
                    CompatVerdict.Reject(
                        "数据 schema ${data.canonical} 高于内核 ${core.canonical}，且无可用迁移链，本内核不试读",
                    )
                } else {
                    CompatVerdict.Migrate(chain)
                }
            }
        }
    }
}
