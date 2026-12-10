package io.legado.app.port

import io.legado.app.core.port.ImageExport2Port
import io.legado.app.core.port.RasterImage
import io.legado.app.core.port.VectorArt

/**
 * [ImageExport2Port] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 仓内唯一既有 PNG 编码点（FU-257 规定 `compress(Bitmap…)` 只允许出现在一个实现类）：
 *    `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:1309`
 *    `if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {`
 *  - 编码产物取字节：
 *    `app/src/main/java/io/legado/app/ui/widget/dialog/BottomWebViewDialog.kt:1312`
 *    `val bytes = output.toByteArray()`
 *  - 平台位图装配既有先例：
 *    `app/src/main/java/io/legado/app/utils/SvgUtils.kt:132`
 *    `Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)`
 *  - 既有 SVG 能力仅为解码（`SVG.getFromInputStream`），无矢量 → SVG 文本编码器：
 *    `app/src/main/java/io/legado/app/utils/SvgUtils.kt:68`
 *    `val svg = SVG.getFromInputStream(inputStream)`
 *
 * TODO(R3 接线)：把 [exportPng] 桥到既有 PNG 编码件；[exportSvg] 待矢量编码器落地后再接。
 * 在核实可调用的既有 API 之前，本类不臆造编码方法名；当前两个方法都返回显式失败态 `null`，
 * 不外抛。core 侧消费方只依赖 [ImageExport2Port] 接口，grep 不到本实现类名（R4）。
 */
class ImageExport2PortAdapter : ImageExport2Port {

    override fun exportPng(image: RasterImage): ByteArray? {
        // TODO(R3)：RasterImage → 平台位图装配后走既有 PNG 编码；无已核实 API 前返回 null。
        return null
    }

    override fun exportSvg(vec: VectorArt): String? {
        // TODO(R3)：仓内无矢量 → SVG 文本编码器；无已核实 API 前返回 null。
        return null
    }
}
