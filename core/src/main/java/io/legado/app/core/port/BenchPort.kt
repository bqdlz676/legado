package io.legado.app.core.port

/**
 * FU-132 文风基准测算端口（core 纯 JVM 接缝；接口只给方法签名与 KDoc 契约，零实现）。
 *
 * 为什么需要它：单本书正文要与 100 部打包预跑的文风基准比对（句长、虚词、用典、格律、
 * 韵脚、平仄等特征项）；一旦测算直连资产文件 / 平台读取层，纯 JVM 单测无法喂一段正文
 * 断言特征口径，基准常量也容易在调用侧被各自重算出第二套。本端口把「一段正文 → 文风
 * 特征与基准贴近度」抽象出去：基准常量只由装配层从既有 `wenFeng_benchmark` 件读取，
 * 调用方只认 [BenchPort] 接口。
 *
 * 基准常量出处（R3：禁重算常量）：
 *  - 规格登记的基准件为 `assets/wenFeng_benchmark.json`（100 部打包预跑聚合特征，不复制
 *    正文）；开写前 grep 记录：docs 仅登记该路径引用（`docs/交接-语料R2.md:21`
 *    `目标产物：assets/wenFeng_benchmark.json`），assets 目录下该实体文件尚未落盘。
 *  - 基准常量未就位前，适配器走显式缺失态（TODO(R3)），不在端口 / 测试内臆造阈值或
 *    贴近度常量；基准 JSON 落盘后由装配层一次性挂接，调用侧不另算。
 *
 * 边界：
 *  - 只出特征值与贴近度，不做选目 / 语料登记；100 部预跑归数据侧 build-books 流程。
 *  - 空正文返回空特征表与缺失态，不抛异常穿透。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface BenchPort {

    /**
     * 对正文 [text] 跑文风特征测算，返回与基准分布的比对结果。
     *
     * @param text 待测算正文；空串返回空特征表，贴近度按缺失态口径给 0.0。
     * @return 文风测算结果；基准未接通时 [BenchResult.baselineMissing] 为 `true`，
     *   贴近度不可比，调用方不得据此打分。
     */
    fun measure(text: String): BenchResult
}

/**
 * 单项文风特征（纯 DTO）。
 *
 * @param key 特征项稳定键（句长 / 虚词 / 用典 / 格律 / 韵脚 / 平仄等口径键，跨次不变）。
 * @param value 特征归一值；口径由基准 JSON 定义，本层不假定量纲。
 */
data class BenchFeature(
    val key: String,
    val value: Double,
)

/**
 * 文风测算结果（纯 DTO，不携带平台句柄）。
 *
 * @param textLength 输入正文字符数（UTF-16 码元口径，与 `String.length` 对齐，非字节数）。
 * @param features 特征项清单；基准未接通 / 空正文可为空表，不填伪特征。
 * @param closeness 与基准分布的贴近度，归一区间 `[0.0, 1.0]`；1.0 最贴近，0.0 最疏离；
 *   基准缺失态恒给 0.0，实现层不得返回区间外数值。
 * @param baselineMissing 基准常量是否缺失；`true` = `wenFeng_benchmark` 未接通，
 *   [closeness] 不可比，详情 / 报告须显式标注基准未就位，不得把 0.0 当成真实疏离结论。
 */
data class BenchResult(
    val textLength: Int,
    val features: List<BenchFeature>,
    val closeness: Double,
    val baselineMissing: Boolean,
)
