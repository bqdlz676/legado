package io.legado.app.core.host.cloudblank

/**
 * 云纹压印·空态归类主机。
 *
 * 把云头为零、半径为零、本宽非法三类空态分别落到文案键与建议上，
 * 齐备时给出就绪键，半径逾本宽时归入降级。
 *
 * 归类约定：
 * 1. 任一输入为负先判失败；空态按云头、半径、本宽的先后顺序命中。
 * 2. 空态与降级均带文案键与建议，失败态只给原因，不用 null 兜底。
 * 3. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class CloudBlankHost {

    /** 依据模型输入归类空态，返回四态之一。 */
    fun resolve(model: CloudBlankModel): CloudBlankState {
        if (model.headCount < 0 || model.radius < 0 || model.boardWidth < 0) {
            return CloudBlankState.Failed(
                "存在负向输入：headCount=${model.headCount}, radius=${model.radius}, boardWidth=${model.boardWidth}"
            )
        }

        val headCount = model.headCount
        val radius = model.radius
        val boardWidth = model.boardWidth

        if (headCount == 0) {
            val stats = CloudBlankStats(
                copyKey = "cloud.blank.head_zero",
                suggestion = "云头为零：补入云头数再排云纹",
                headCount = headCount,
                radius = radius,
                boardWidth = boardWidth
            )
            return CloudBlankState.Empty(stats)
        }

        if (radius == 0) {
            val stats = CloudBlankStats(
                copyKey = "cloud.blank.radius_zero",
                suggestion = "涡卷半径为零：给定有效半径后再入版",
                headCount = headCount,
                radius = radius,
                boardWidth = boardWidth
            )
            return CloudBlankState.Empty(stats)
        }

        if (boardWidth == 0) {
            val stats = CloudBlankStats(
                copyKey = "cloud.blank.width_invalid",
                suggestion = "本宽非法：请先给定有效排版宽",
                headCount = headCount,
                radius = radius,
                boardWidth = boardWidth
            )
            return CloudBlankState.Empty(stats)
        }

        if (radius > boardWidth) {
            val stats = CloudBlankStats(
                copyKey = "cloud.blank.overflow",
                suggestion = "涡卷半径超出本宽：建议收小半径或放宽本宽",
                headCount = headCount,
                radius = radius,
                boardWidth = boardWidth
            )
            return CloudBlankState.Degraded(stats, "半径 $radius 超出本宽 $boardWidth")
        }

        val readyStats = CloudBlankStats(
            copyKey = "cloud.blank.none",
            suggestion = "参数齐备，可入版排版",
            headCount = headCount,
            radius = radius,
            boardWidth = boardWidth
        )
        return CloudBlankState.Ready(readyStats)
    }
}
