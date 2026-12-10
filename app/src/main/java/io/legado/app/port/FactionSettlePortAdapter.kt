package io.legado.app.port

import io.legado.app.core.port.FactionDelta
import io.legado.app.core.port.FactionSettlePort
import io.legado.app.core.port.FactionState

/**
 * [FactionSettlePort] 的唯一生产实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「阵营状态 → 结算回执」的出口收敛，不在本类内重写势力归并 / 角色裁决规则（R3）。
 * 被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `app/src/main/java/io/legado/app/ui/map/globe/replay/campaign/CampaignSide.kt:7`
 *    `data class CampaignSide(id, name)` —— 战役一方登记。
 *  - `app/src/main/java/io/legado/app/ui/map/globe/replay/FactionPalette.kt:43`
 *    `fun tokenOf(factionId: String): Long` —— 阵营配色 token 解析。
 *  - `app/src/main/java/io/legado/app/ui/map/sandbox/PowerSector.kt:19`
 *    `data class PowerPolygon(id, name, role, fromYear, toYear, pts)` —— 势力多边形。
 *  - `app/src/main/java/io/legado/app/ui/map/crossing/model/Enums.kt:209`
 *    `enum class FactionRole` —— 阵营角色口径（OWN / ENEMY / ALLY / NEUTRAL）。
 *
 * 为什么构造注入结算 lambda 而不在本类直连势力件：保持适配器可在纯 JVM 环境装配测试；
 * 既有势力件的绑定推迟到启动接线层，lambda 内才允许调用既有势力件。
 *
 * 〔未命中显式失败〕空白 / 查无阵营 id 不进 lambda，直接落空回执 [FactionDelta.failed]；
 * 本类不补约数、不猜指标增量。既有势力件尚未暴露「结算前后双列」统一出口，逐点接线留
 * TODO(R3)；不在 Adapter 内自造势力归并规则。
 */
class FactionSettlePortAdapter(
    private val settle: (FactionState) -> FactionDelta,
) : FactionSettlePort {

    override fun settle(state: FactionState): FactionDelta {
        if (state.factionId.isBlank()) {
            return FactionDelta(factionId = "", changes = emptyList(), failed = true)
        }
        return settle(state)
    }
}
