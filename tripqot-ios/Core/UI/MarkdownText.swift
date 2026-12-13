import SwiftUI

/// Web版の掲示板投稿(Markdown)を軽量に描画する。
/// Android 版 `ui/MarkdownText.kt` と同一仕様。
/// 対応: 見出し(#/##/###)、太字、斜体、インラインコード、リンク、裸のURL、画像、箇条書き、番号付きリスト、引用。
/// 完全な CommonMark ではなく、実用上必要な範囲に限定した簡易レンダラ。
struct MarkdownText: View {
    let text: String?
    var font: Font = .body
    var color: Color = .primary
    var onLinkClick: ((String) -> Void)? = nil

    private static let imageLine = try! NSRegularExpression(pattern: #"^!\[(.*?)\]\((\S+?)\)\s*$"#)
    private static let numberedLine = try! NSRegularExpression(pattern: #"^\d+\.\s"#)

    var body: some View {
        let source = (text ?? "").replacingOccurrences(of: "\r\n", with: "\n")
        VStack(alignment: .leading, spacing: 2) {
            ForEach(Array(source.components(separatedBy: "\n").enumerated()), id: \.offset) { _, rawLine in
                lineView(rawLine)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .environment(\.openURL, OpenURLAction { url in
            if let onLinkClick {
                onLinkClick(url.absoluteString)
            } else {
                openURLString(url.absoluteString)
            }
            return .handled
        })
    }

    @ViewBuilder
    private func lineView(_ rawLine: String) -> some View {
        let line = trimmedTrailing(rawLine)
        if line.trimmingCharacters(in: .whitespaces).isEmpty {
            Text(" ").font(font)
        } else if line.hasPrefix("### ") {
            Text(markdownInline(String(line.dropFirst(4)), color: color))
                .font(.subheadline.weight(.bold))
                .foregroundStyle(color)
        } else if line.hasPrefix("## ") {
            Text(markdownInline(String(line.dropFirst(3)), color: color))
                .font(.headline.weight(.bold))
                .foregroundStyle(color)
        } else if line.hasPrefix("# ") {
            Text(markdownInline(String(line.dropFirst(2)), color: color))
                .font(.title2.weight(.bold))
                .foregroundStyle(color)
        } else if line.hasPrefix("> ") {
            Text(markdownInline(String(line.dropFirst(2)), color: color))
                .font(font)
                .foregroundStyle(.secondary)
                .padding(.leading, 8)
        } else if line.hasPrefix("- ") || line.hasPrefix("* ") {
            bulletRow(markdownInline(String(line.dropFirst(2)), color: color))
        } else if Self.numberedLine.firstMatch(in: line, range: NSRange(line.startIndex..<line.endIndex, in: line)) != nil {
            let stripped = line.replacingOccurrences(of: #"^\d+\.\s"#, with: "", options: .regularExpression)
            bulletRow(markdownInline(stripped, color: color))
        } else if line.hasPrefix("![") {
            if let m = Self.imageLine.firstMatch(in: line, range: NSRange(line.startIndex..<line.endIndex, in: line)),
               m.numberOfRanges == 3,
               let altRange = Range(m.range(at: 1), in: line),
               let urlRange = Range(m.range(at: 2), in: line) {
                markdownImage(url: String(line[urlRange]), alt: String(line[altRange]))
            } else {
                Text(markdownInline(line, color: color)).font(font).foregroundStyle(color)
            }
        } else {
            Text(markdownInline(line, color: color)).font(font).foregroundStyle(color)
        }
    }

    private func bulletRow(_ content: AttributedString) -> some View {
        HStack(alignment: .top, spacing: 2) {
            Text("・").font(font)
            Text(content).font(font).foregroundStyle(color)
        }
        .padding(.vertical, 1)
    }

    private func markdownImage(url: String, alt: String) -> some View {
        AsyncImage(url: URL(string: url)) { phase in
            switch phase {
            case .success(let image):
                image.resizable().scaledToFill()
            default:
                Color(uiColor: .secondarySystemBackground)
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 220)
        .clipped()
        .contentShape(Rectangle())
        .onTapGesture {
            if let onLinkClick {
                onLinkClick(url)
            } else {
                openURLString(url)
            }
        }
        .accessibilityLabel(alt.isEmpty ? "" : alt)
    }
}

/// 末尾の空白のみを取り除く（Kotlin の `line.trimEnd()` 相当）。
private func trimmedTrailing(_ s: String) -> String {
    var chars = Array(s)
    while let last = chars.last, last == " " || last == "\t" {
        chars.removeLast()
    }
    return String(chars)
}

/// インライン記法(太字/斜体/コード/リンク/打ち消し/裸URL)を AttributedString へ変換する。
/// Android 版 `MarkdownText.kt` の `inline(...)` 相当。
func markdownInline(_ source: String, color: Color) -> AttributedString {
    var out = AttributedString()
    let chars = Array(source)
    let n = chars.count
    var i = 0

    func startsWith(_ marker: String, at index: Int) -> Bool {
        let mc = Array(marker)
        guard index + mc.count <= n else { return false }
        return Array(chars[index..<(index + mc.count)]) == mc
    }
    func indexOf(_ marker: String, from: Int) -> Int? {
        let mc = Array(marker)
        guard !mc.isEmpty else { return nil }
        var j = from
        while j + mc.count <= n {
            if Array(chars[j..<(j + mc.count)]) == mc { return j }
            j += 1
        }
        return nil
    }
    func appendPlain(_ index: Int) {
        out += AttributedString(String(chars[index]))
    }
    func appendLink(_ label: String, url: String) {
        var seg = AttributedString(label)
        seg.link = URL(string: url)
        seg.foregroundColor = Theme.brand
        out += seg
    }

    while i < n {
        if startsWith("**", at: i) {
            if let end = indexOf("**", from: i + 2), end > i {
                var seg = AttributedString(String(chars[(i + 2)..<end]))
                seg.inlinePresentationIntent = .stronglyEmphasized
                out += seg
                i = end + 2
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("`", at: i) {
            if let end = indexOf("`", from: i + 1), end > i {
                var seg = AttributedString(String(chars[(i + 1)..<end]))
                seg.inlinePresentationIntent = .code
                seg.backgroundColor = Color.black.opacity(0.13)
                out += seg
                i = end + 1
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("![", at: i) {
            if let close = indexOf("]", from: i + 2), close > i,
               close + 1 < n, chars[close + 1] == "(",
               let end = indexOf(")", from: close + 2), end > close + 1 {
                appendLink(String(chars[(i + 2)..<close]), url: String(chars[(close + 2)..<end]))
                i = end + 1
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("[", at: i) {
            if let close = indexOf("]", from: i + 1), close > i,
               close + 1 < n, chars[close + 1] == "(",
               let end = indexOf(")", from: close + 2), end > close + 1 {
                appendLink(String(chars[(i + 1)..<close]), url: String(chars[(close + 2)..<end]))
                i = end + 1
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("~~", at: i) {
            if let end = indexOf("~~", from: i + 2), end > i {
                var seg = AttributedString(String(chars[(i + 2)..<end]))
                seg.inlinePresentationIntent = .strikethrough
                out += seg
                i = end + 2
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("*", at: i) || startsWith("_", at: i) {
            let marker = String(chars[i])
            if let end = indexOf(marker, from: i + 1), end > i + 1 {
                var seg = AttributedString(String(chars[(i + 1)..<end]))
                seg.inlinePresentationIntent = .emphasized
                out += seg
                i = end + 1
            } else {
                appendPlain(i); i += 1
            }
        } else if startsWith("http://", at: i) || startsWith("https://", at: i) {
            var end = i
            while end < n, !chars[end].isWhitespace,
                  chars[end] != ")", chars[end] != "）", chars[end] != "<", chars[end] != ">" {
                end += 1
            }
            let trailing = Set("、。,.!?;:".map { $0 })
            while end > i, trailing.contains(chars[end - 1]) { end -= 1 }
            appendLink(String(chars[i..<end]), url: String(chars[i..<end]))
            i = end
        } else {
            appendPlain(i); i += 1
        }
    }
    return out
}
