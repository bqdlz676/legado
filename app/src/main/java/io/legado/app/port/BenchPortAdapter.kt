package io.legado.app.port

import io.legado.app.core.port.BenchFeature
import io.legado.app.core.port.BenchPort
import io.legado.app.core.port.BenchResult

/**
 * [BenchPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做正文特征测算与基准比对出口，不重算 / 内置任何基准常量（R3）。
 *
 * 基准常量出处（开写前 grep 记录，R3 禁重算常量）：
 *  - 规格登记基准件：`assets/wenFeng_benchmark.json`（100 部打包预跑聚合特征）。
 *  - grep 命中现状：仓内仅 docs 登记该路径引用——`docs/交接-语料R2.md:21`
 *    `目标产物：assets/wenFeng_benchmark.json`；`app/src/main/assets/` 下未命中该
 *    实体文件，基准聚合特征尚未落盘。
 *
 * 〔未命中显式失败〕基准 JSON 未就位前，本适配器不臆造句长 / 虚词 / 用典 / 格律 / 韵脚 /
 * 平仄阈值，也不编贴近度分值：[baselineWired] 显式为 `false`，[measure] 结果恒带
 * [BenchResult.baselineMissing] = `true`、贴近度 0.0。基准件落盘后由接线单挂接读取，
 * 调用侧不得把缺失态的 0.0 当成真实疏离结论。
 *
 * @param featureExtractor 特征项测算注入；缺省返回空表。基准接通前只出正文自算特征，
 *   不参与与基准的打分比对。
 */
class BenchPortAdapter(
    private val featureExtractor: (String) -> List<BenchFeature> = { emptyList() },
) : BenchPort {

    /** 基准常量是否已接通 `wenFeng_benchmark`；未接通显式为 `false`（TODO(R3)）。 */
    val baselineWired: Boolean = false

    override fun measure(text: String): BenchResult {
        // TODO(R3): 挂接 assets/wenFeng_benchmark.json 聚合特征常量并算贴近度；
        // 开写前 grep 未命中基准实体文件，此处禁止补写阈值 / 权重常量。
        val features = if (text.isEmpty()) emptyList() else featureExtractor(text)
        return BenchResult(
            textLength = text.length,
            features = features,
            closeness = 0.0,
            baselineMissing = true,
        )
    }
}
