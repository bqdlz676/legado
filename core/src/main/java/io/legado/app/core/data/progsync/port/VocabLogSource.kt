package io.legado.app.core.data.progsync.port

import io.legado.app.core.data.progsync.VocabLogEntry

/**
 * 生字本数据源端口（后置接线，本单不建表）。
 *
 * 〔现状口径，勿冒充已通〕基线仓里 **vocab_log 表尚不存在**：没有 Room `@Entity`、没有 DAO、
 * 没有 appDb 接入。本单只预留这个取数端口，供未来建表单实现：
 *  - 先在 `app/data/entities` 建 VocabLog 实体、`app/data/dao` 建 VocabLogDao，并接入 AppDatabase；
 *  - 再写一个本端口的 app 侧实现，从 DAO 读出全量行映射成 [VocabLogEntry]；
 *  - 同步编排层在生成 [io.legado.app.core.data.progsync.ProgSyncKind.VOCAB_LOG] 文档时调用本端口。
 *
 * 〔边界〕在表落地之前，生产装配拿不到实现；测试可注入内存假实现。本端口不假设表名字段，
 * 列名映射归建表单。
 */
interface VocabLogSource {

    /** 取生字本全量条目快照；无数据返回空列表，不抛异常。 */
    fun snapshot(): List<VocabLogEntry>
}
