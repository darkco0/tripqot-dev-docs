import SwiftUI

/// アプリ全体の配色トークン。Android 版 `ui/Theme.kt` の
/// lightColorScheme / darkColorScheme と同じ値を持つ。
enum Theme {
    // MARK: - ライト
    static let primaryLight = Color(hex: 0xEA6F08)
    static let onPrimaryLight = Color(hex: 0xFFFFFF)
    static let primaryContainerLight = Color(hex: 0xFFE0C7)
    static let secondaryLight = Color(hex: 0xED8936)
    static let backgroundLight = Color(hex: 0xFFF8F3)
    static let surfaceLight = Color(hex: 0xFFFFFF)

    // MARK: - ダーク
    static let primaryDark = Color(hex: 0xFFB27A)
    static let onPrimaryDark = Color(hex: 0x4A2400)
    static let primaryContainerDark = Color(hex: 0x6E3A00)
    static let secondaryDark = Color(hex: 0xF0A15C)
    static let backgroundDark = Color(hex: 0x101418)
    static let surfaceDark = Color(hex: 0x1A1F24)

    /// ブランドのオレンジ。タブ選択色・強調ボタンなどに使う。
    static let brand = primaryLight
}

extension Color {
    /// `0xRRGGBB` 形式の 16 進数から色を作る。
    init(hex: UInt32) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}
