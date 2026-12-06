# 写码 W607 · 摘录卡片水印与署名版式（core/compute/card/watermark 三包）

范围：仅新建 `core/src/main/java/io/legado/app/core/compute/card/watermark/{mark,tile,sign}/` 12 件主代码 + 3 件 JUnit4 测试；未改既有 card 五件（CardPlate/TextWrap/CardDrawCommands/CardCrop/ExportPlan），未 git add/commit/push，未本地编译，未联网。

## §件头结论
- mark：WatermarkKind（角标署名/整幅斜纹/底部署名条 三类）、WatermarkBox（矩形占位 + 锚点角 + 安全边距，越界钳回画布内）、WatermarkFit（按字号×字数估宽等比缩到可用宽，最小字号下限保护并留 floorHit）、WatermarkOpacity（暗/亮两档固定取值，只按明暗档给，钳 0..1）。
- tile：TileLattice（行距列距按画布对角线定，行列向上取整铺满，末格不越界）、TileRotate（30/45/60 固定档，挑最贴近长宽比倾角的档）、TileSkip（与署名矩形有公共面积的格子整格剔除）、TileCount（总格/保留格/剔除格快照与剔除占比，空网格不除零）。
- sign：SignatureLayout（贴底居中/右下，条高按字号档，左右留白对称）、SignatureText（作者+出处两段，缺一回落另一段，全缺非空默认文案）、SignatureGuard（与正文末行相交先下移署名，下移仍出画布记需正文减行，固定策略）、WatermarkTrace（类型/格数/剔除格/是否降档留痕，不可变）。
- 纯 JVM：无 android / androidx / IO / 时间 / 协程 / 日志 / 随机 / 系统钟；坐标整数 px、原点左上；测试仅 `org.junit.Test` + `org.junit.Assert.*`。

## §查重记录
DUP: 对照既有 `core/compute/card/` 五件（CardPlate 三段带高与顶边 px、TextWrap 折行、CardDrawCommands 绘制指令、CardCrop 预设尺寸与裁切、ExportPlan 导出计划）——本包独立声明矩形/档位/留痕全部字段，不引用既有五件；水印几何与版式丈量分层互不替代；同名校验类分居不同包，无 FQN 碰撞；既有件未重写、未删改。

## §契约（类名 + 关键签名）
- mark/WatermarkKind：`enum WatermarkKind { CornerStamp, DiagonalTile, FooterSignature }`。
- mark/WatermarkBox：`data class WatermarkBox(x,y,width,height,anchor,marginPx)`；`Anchor{TOP_LEFT,TOP_RIGHT,BOTTOM_LEFT,BOTTOM_RIGHT}`；`companion clamp(canvasWidthPx,canvasHeightPx,desiredWidthPx,desiredHeightPx,anchor,marginPx)`。
- mark/WatermarkFit：`data class WatermarkFit(fontSizePx,scale,estimatedWidthPx,fits,floorHit)`；`object WatermarkFits.fit(text,fontSizePx,availableWidthPx,minFontSizePx)`。
- mark/WatermarkOpacity：`enum ToneTier{LIGHT,DARK}`；`object WatermarkOpacity.opacity(tier)`、`clamp(value)`；`LIGHT_OPACITY=0.12`、`DARK_OPACITY=0.18`。
- tile/TileLattice：`data class LatticeCell(x,y,width,height)`；`data class TileLattice(columns,rows,pitchXPx,pitchYPx,cells)`；`object TileLattices.build(canvasWidthPx,canvasHeightPx)`。
- tile/TileRotate：`data class RotationAngle(degrees)`；`object TileRotates.pick(w,h)`；`BUCKETS=[30,45,60]`。
- tile/TileSkip：`data class RectBox(x,y,width,height)`；`data class SkipResult(kept,skipped)`；`object TileSkips.filter(cells,signRect)`、`intersects(a,b)`。
- tile/TileCount：`data class TileCount(totalCells,keptCells,skippedCells)`；`skippedRatio`；`companion from(total,skipped)`、`EMPTY`。
- sign/SignatureLayout：`enum SignatureAlign{CENTER,BOTTOM_RIGHT}`；`data class SignatureBand(x,y,width,height,align,leftMarginPx,rightMarginPx)`；`object SignatureLayouts.arrange(w,h,textWidthPx,fontSizePx,paddingPx,align)`。
- sign/SignatureText：`data class SignatureText(text,authorPart,sourcePart,fallbackUsed)`；`object SignatureTexts.compose(author,source)`；`DEFAULT_SIGNATURE="落文摘录"`。
- sign/SignatureGuard：`enum GuardAction{SHIFT_SIGNATURE_DOWN,TRIM_BODY_LINE}`；`enum GuardState{OK,CONFLICT}`；`data class BodyLineBox(x,y,width,height)`；`data class GuardVerdict(state,action,adjustedBand,gapPx,needsTrimBody)`；`object SignatureGuards.guard(bodyLastLine,band,canvasHeightPx)`；`FIXED_ACTION=SHIFT_SIGNATURE_DOWN`。
- sign/WatermarkTrace：`data class WatermarkTrace(kind,totalCells,skippedCells,downgradeNeeded)`；`companion of(kind,totalCells,skippedCells,downgradeNeeded)`、`EMPTY`。

## §测试清单与未验证项
- WatermarkMarkTest 8 用例：三锚点贴角坐标、超大尺寸压回可用区与负边距钳 0、短文案保字号、长文案等比缩宽、字号下限保护与 floorHit、空串零宽、明暗档取值与 0..1 钳制、三类枚举齐全；断言 35 条。
- WatermarkTileTest 5 用例：行列取整铺满且末格不越界、三档旋转按长宽比挑选、相交格剔除且保留格无相交、相离矩形全保留、格数拆账/占比/空网格不除零/超限剔除钳制；断言 31 条。
- WatermarkSignTest 9 用例：两段拼装、单段回落、全缺默认非空文案、居中对称留白、右下贴边、无相交放行、相交下移、下移出画布记减行、留痕快照与空留痕；断言 43 条。
- 未验证：编译与单测运行待云端 CI；落图着色/皮肤色板/位图缩放不属本层；正文实际减行由上层执行。

RECEIPT: W607 | 新建 15（main 12 + test 3）| 测试 3 件 断言 ≥11/件 | 判废 0 | 对照既有 card 五件
CI: 待云端（本地禁编译、禁 add/commit/push）
OUT: docs/写码-W607-批单-cardwatermark-20261206.md
