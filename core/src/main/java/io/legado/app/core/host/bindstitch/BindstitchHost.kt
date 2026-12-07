package io.legado.app.core.host.bindstitch

/**
 * 书脊针孔排布宿主。
 * 为什么单独算：孔数、孔位、末孔余量、补针判定必须共用同一条栅格轴，
 * 分开算会出现"孔位到不了脊底"或"补针与末孔重叠"。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class BindstitchHost {

    fun resolve(input: BindstitchInput): BindstitchResult {
        if (input.spineHeight < 0) {
            return BindstitchResult.Failed(CODE_ILLEGAL_HEIGHT, KEY_ILLEGAL_HEIGHT)
        }
        if (input.stitchPitch <= 0) {
            return BindstitchResult.Failed(CODE_ILLEGAL_PITCH, KEY_ILLEGAL_PITCH)
        }
        if (input.spineHeight == 0) {
            return BindstitchResult.Empty(KEY_NO_HEIGHT)
        }
        if (input.spineHeight < input.stitchPitch) {
            return BindstitchResult.Degraded(
                holeCount = 1,
                soleY = 0,
                reasonKey = KEY_SHORT_SPINE
            )
        }
        val holes = holePositions(input.spineHeight, input.stitchPitch)
        val remainder = tailRemainder(input.spineHeight, input.stitchPitch)
        val extra = needExtraStitch(input.spineHeight, input.stitchPitch)
        return BindstitchResult.Ready(
            holeCount = holes.size,
            holeY = holes,
            tailRemainder = remainder,
            needExtraStitch = extra
        )
    }

    /** 孔位栅格：从脊顶 0 起，每针距一孔；参数非法给空表，不抛异常。 */
    fun holePositions(spineHeight: Int, stitchPitch: Int): List<Int> {
        if (spineHeight <= 0 || stitchPitch <= 0) return emptyList()
        val count = spineHeight / stitchPitch
        val out = ArrayList<Int>(count)
        var cursor = 0
        while (cursor < count) {
            out.add(cursor * stitchPitch)
            cursor += 1
        }
        return out
    }

    /** 末孔余量：脊高减末孔坐标；除前判零，非法给 0。 */
    fun tailRemainder(spineHeight: Int, stitchPitch: Int): Int {
        if (spineHeight <= 0 || stitchPitch <= 0) return 0
        return spineHeight % stitchPitch
    }

    /** 是否补一针：余量达到针距三分之二（整数比较 R*3 ≥ P*2）时补；余量为零不补。 */
    fun needExtraStitch(spineHeight: Int, stitchPitch: Int): Boolean {
        if (spineHeight <= 0 || stitchPitch <= 0) return false
        val remainder = spineHeight % stitchPitch
        if (remainder == 0) return false
        return remainder * EXTRA_NUM >= stitchPitch * EXTRA_DEN
    }

    /** 第 index 孔的纵坐标：越界给末孔坐标，不返回空值。 */
    fun holeYAt(index: Int, spineHeight: Int, stitchPitch: Int): Int {
        if (index < 0 || stitchPitch <= 0) return 0
        val count = if (spineHeight <= 0) 0 else spineHeight / stitchPitch
        val clamped = if (index > count) count else index
        return clamped * stitchPitch
    }

    /** 补针候选位置：落在末孔与脊底之间的中点；余量不足时给末孔坐标。 */
    fun extraStitchY(spineHeight: Int, stitchPitch: Int): Int {
        if (spineHeight <= 0 || stitchPitch <= 0) return 0
        val last = (spineHeight / stitchPitch) * stitchPitch
        if (last >= spineHeight) return last
        return last + (spineHeight - last) / 2
    }

    companion object {
        const val CODE_ILLEGAL_HEIGHT = 1
        const val CODE_ILLEGAL_PITCH = 2

        const val KEY_ILLEGAL_HEIGHT = "bind.stitch.illegal_height"
        const val KEY_ILLEGAL_PITCH = "bind.stitch.illegal_pitch"
        const val KEY_NO_HEIGHT = "bind.stitch.no_height"
        const val KEY_SHORT_SPINE = "bind.stitch.short_spine"

        private const val EXTRA_NUM = 3
        private const val EXTRA_DEN = 2
    }
}
