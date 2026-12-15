package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 降级档位的 View → Compose 单向镜像通道（N-049 接线二）。
 *
 * 为什么需要它：档位的**唯一判定源**留在 [VerticalPageView]——它是全阅读页唯一拿到
 * 每帧耗时的地方；Compose 叠层拿不到帧时钟，不能再判一遍预算。而叠层
 * （[CandlelightOverlay]）要按档位决定画不画颗粒 / 烛光，于是由 View 在每次 decide 后
 * 把档位回写到这里，Compose 侧组合期读 [current] 即可。
 *
 * 本件**不做任何降级判定**：没有第二套 decide、没有第二套阈值，开关口径全部归 [OpenBudget]；
 * 本件只是一个可观察的单向镜像槽。
 *
 * 为什么自持 Compose State：叠层在 `InkReaderShell` 内组合，Shell 不在本线改动范围；把档位
 * 当参数逐层传进叠层要改禁碰地盘。holder 自持 `mutableStateOf`，View 回写即触发订阅了该
 * state 的叠层重组，通道最短、不新增宿主接线。
 *
 * 跨会话复位：阅读页 View detach 后再 attach（返回阅读页 / 配置变更），上一会话卡顿不该把
 * 低档带进来；[VerticalPageView] 在 attach 时调 [reset] 回到满配。会话内仍遵守「只升不降」：
 * 本件不提供回升接口。
 */
internal object OpenBudgetStage {

    private val stageState = mutableStateOf(OpenBudget.Stage.Full)

    /** 当前降级档位；View 回写，Compose 叠层组合期只读。 */
    var current: OpenBudget.Stage
        get() = stageState.value
        set(value) { stageState.value = value }

    /** 新会话复位到满配：清掉上一阅读会话残留的低档，避免一进阅读就少一层装饰。 */
    fun reset() { stageState.value = OpenBudget.Stage.Full }
}
