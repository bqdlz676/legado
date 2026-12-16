package io.legado.app.core.text.layout.squeeze

/**
 * 挤压 / 让行 / 断点 / 残余统计只读快照（不可变）。
 *
 * 〔口径〕各类裁决次数按本层档位累计；`invalidCount` 同一桶收挤压非法与让行非法两类；
 * 平均压缩量只取被压过的行，以每字回缩量求均值，未压行不稀释分母；无压行记 0.0，不除零。
 * 快照只出量，不回写任何裁决结果。
 */
data class SqueezeStatsSnapshot(
    val lineCount: Int,
    val fitsCount: Int,
    val pressedCount: Int,
    val tooMuchCount: Int,
    val noRoomCount: Int,
    val invalidCount: Int,
    val inlineCount: Int,
    val giveLineCount: Int,
    val mustPressCount: Int,
    val punctBreakCount: Int,
    val spaceBreakCount: Int,
    val hardBreakCount: Int,
    val emptyCount: Int,
    val flushCount: Int,
    val spreadCount: Int,
    val raggedCount: Int,
    val averageCompressPx: Double,
    val givenLineCount: Int,
)

/**
 * 统计累加器：排版循环边裁决边记，[snapshot] 出不可变快照。
 *
 * 〔为什么累加与裁决分离〕四个裁决面各有入口，分散自报会让口径漂移；
 * 单一累加点按档位归桶，对外只暴露快照，调试回执不得就地改计数。
 */
class SqueezeStats {

    private var lineCount = 0
    private var fits = 0
    private var pressed = 0
    private var tooMuch = 0
    private var noRoom = 0
    private var invalid = 0
    private var inline = 0
    private var giveLine = 0
    private var mustPress = 0
    private var punctBreak = 0
    private var spaceBreak = 0
    private var hardBreak = 0
    private var empty = 0
    private var flush = 0
    private var spread = 0
    private var ragged = 0
    private var compressSum = 0.0

    /**
     * 记录一行的四件裁决。
     *
     * @param press 行内挤压裁决。@param give 整段让行裁决。
     * @param br 断点裁决。@param res 残余对齐裁决。
     */
    fun record(
        press: PressVerdict,
        give: GiveVerdict,
        br: BreakVerdict,
        res: ResidueVerdict,
    ) {
        lineCount += 1

        when (press) {
            is PressVerdict.Fits -> fits += 1
            is PressVerdict.Pressed -> {
                pressed += 1
                compressSum += (press.originalPerCharPx - press.pressedPerCharPx).coerceAtLeast(0.0)
            }
            is PressVerdict.TooMuch -> tooMuch += 1
            is PressVerdict.NoRoom -> noRoom += 1
            is PressVerdict.Invalid -> invalid += 1
        }

        when (give) {
            is GiveVerdict.Inline -> inline += 1
            is GiveVerdict.GiveLine -> giveLine += 1
            is GiveVerdict.MustPress -> mustPress += 1
            is GiveVerdict.Invalid -> invalid += 1
        }

        when (br) {
            is BreakVerdict.PunctBreak -> punctBreak += 1
            is BreakVerdict.SpaceBreak -> spaceBreak += 1
            is BreakVerdict.HardBreak -> hardBreak += 1
            is BreakVerdict.Empty -> empty += 1
        }

        when (res) {
            is ResidueVerdict.Flush -> flush += 1
            is ResidueVerdict.Spread -> spread += 1
            is ResidueVerdict.Ragged -> ragged += 1
        }
    }

    /** 出只读快照；平均压缩量 = 压行回缩总量 / 压行数，无压行记 0.0。 */
    fun snapshot(): SqueezeStatsSnapshot {
        val average = if (pressed == 0) 0.0 else compressSum / pressed
        return SqueezeStatsSnapshot(
            lineCount = lineCount,
            fitsCount = fits,
            pressedCount = pressed,
            tooMuchCount = tooMuch,
            noRoomCount = noRoom,
            invalidCount = invalid,
            inlineCount = inline,
            giveLineCount = giveLine,
            mustPressCount = mustPress,
            punctBreakCount = punctBreak,
            spaceBreakCount = spaceBreak,
            hardBreakCount = hardBreak,
            emptyCount = empty,
            flushCount = flush,
            spreadCount = spread,
            raggedCount = ragged,
            averageCompressPx = average,
            givenLineCount = giveLine,
        )
    }
}
