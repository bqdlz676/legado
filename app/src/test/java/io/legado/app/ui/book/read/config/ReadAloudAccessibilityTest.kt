package io.legado.app.ui.book.read.config

/**
 * 朗读钮无障碍标签测试（原 1 例已随旧朗读弹窗退役）。
 *
 * 退役背景：旧 `ReadAloudDialog.kt` 的 `upPlayState()` 按播放/暂停态回填 `R.string.pause` /
 * `R.string.audio_play`、`TooltipCompat.setTooltipText` 后于文案、动态更新 `ivPlayPause.contentDescription`，
 * 该弹窗随 08fd6668b 整链路删除。新竖排壳底栏朗读钮未接动态 contentDescription / tooltip，
 * 屏幕阅读器可能读到固定「朗读」（缺口 B-朗读钮无障碍标签）。
 *
 * 已退役用例：`play pause tooltip follows its dynamic accessibility label`
 *  → 旧 ReadAloudDialog.upPlayState() 动态文案/tooltip/contentDescription → 新壳无等价物。
 *
 * 缺口登记：B-朗读面板（朗读钮按播放/暂停态回填 contentDescription 与 tooltip，避免固定文案）。
 */
class ReadAloudAccessibilityTest
