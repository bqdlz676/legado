package io.legado.app.ui.book.read

/**
 * 阅读内边距面板测试（原 6 例已随旧横排通道退役）。
 *
 * 退役背景：旧 `dialog_read_padding.xml`（上下左右四枚 DetailSeekBar、上/中/下区域按钮、
 * 锁定左右/上下/显示行开关）与对应控制器随 08fd6668b 整链路删除。新竖排壳样式面板
 * `ReadStyleConfigPanel.kt` 目前仅有正文行距 / 标题行距 / 标题数字间距 / 提示字号四条滑杆，
 * 未承接四向内边距、区域切换、内边距重置与锁定开关。
 *
 * 已退役用例（原断言 → 旧锁对象 → 新壳无等价物）：
 *  1. `padding panel uses four shared controls` → 旧 dialog_read_padding.xml 四枚 DetailSeekBar
 *  2. `vertical padding supports the extended range` → 上下滑杆 max=400
 *  3. `horizontal padding keeps the compact range` → 左右滑杆 max=100
 *  4. `padding sliders keep compact controls and long press` → 滑杆 40dp 高 / 28dp 钮 / 24dp 图标 / repeatOnLongPress
 *  5. `region controls remain equal and aligned with reset` → 上/中/下区域按钮等宽 + 重置钮
 *  6. `binary options use accessible switches` → 锁定左右/上下/显示行开关与无障碍文案
 *
 * 缺口登记：A-阅读样式面板（四向内边距滑杆、区域切换、重置钮、锁定开关、长按重复滑杆）。
 * 面板补齐后在 `ReadStyleConfigPanel.kt` / `InkStylePanelSheet.kt` 重建 Compose 锚点断言。
 */
class ReadPaddingLayoutTest
