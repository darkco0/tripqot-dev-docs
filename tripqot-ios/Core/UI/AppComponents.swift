import SwiftUI

// MARK: - ユーティリティ

/// 外部 URL を既定のブラウザ等で開く（Android Components.kt の `openUrl` 相当）。
func openURLString(_ value: String) {
    let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
    guard !trimmed.isEmpty, let url = URL(string: trimmed) else { return }
    #if canImport(UIKit)
    UIApplication.shared.open(url)
    #endif
}

/// 本文中の URL をタップ可能なリンクに変換する（Android `LinkifiedText` 相当）。
func linkified(_ text: String) -> AttributedString {
    guard let regex = try? NSRegularExpression(pattern: #"https?://[^\s<>"'）)】\]]+"#) else {
        return AttributedString(text)
    }
    let ns = text as NSString
    var out = AttributedString()
    var last = 0
    for match in regex.matches(in: text, range: NSRange(location: 0, length: ns.length)) {
        if match.range.location > last {
            out += AttributedString(ns.substring(with: NSRange(location: last, length: match.range.location - last)))
        }
        let urlString = ns.substring(with: match.range)
        var segment = AttributedString(urlString)
        if let url = URL(string: urlString) { segment.link = url }
        out += segment
        last = match.range.location + match.range.length
    }
    if last < ns.length {
        out += AttributedString(ns.substring(from: last))
    }
    return out
}

// MARK: - 日付/時刻フォーマッタ

private let isoDateFormatter: DateFormatter = {
    let f = DateFormatter()
    f.dateFormat = "yyyy-MM-dd"
    f.locale = Locale(identifier: "en_US_POSIX")
    f.timeZone = TimeZone(identifier: "UTC")
    return f
}()

private let timeFormatter: DateFormatter = {
    let f = DateFormatter()
    f.dateFormat = "HH:mm"
    f.locale = Locale(identifier: "en_US_POSIX")
    return f
}()

// MARK: - 画像

/// S3(protected) 画像を非同期で読み込んで表示する（Android `S3Image` 相当）。
struct S3ImageView: View {
    let app: AppState
    let key: String?
    let identityID: String?
    var contentDescription: String? = nil
    var contentMode: ContentMode = .fill
    var background: Color = Color(uiColor: .secondarySystemBackground)
    var fill: Bool = true

    @State private var url: String?

    var body: some View {
        ZStack {
            if let key, !key.isEmpty {
                if let url {
                    AsyncImage(url: URL(string: url)) { phase in
                        switch phase {
                        case .success(let image):
                            image.resizable()
                                .aspectRatio(contentMode: contentMode)
                        case .failure:
                            placeholder(t("common_image_error"))
                        default:
                            ProgressView()
                        }
                    }
                } else {
                    ProgressView()
                }
            } else {
                placeholder(t("common_image_none"))
            }
        }
        .frame(maxWidth: fill ? .infinity : nil, maxHeight: fill ? .infinity : nil)
        .background(background)
        .task(id: "\(key ?? "")#\(identityID ?? "")") {
            guard let key, !key.isEmpty else { url = nil; return }
            url = await app.imageUrl(key: key, identityId: identityID)
        }
    }

    @ViewBuilder
    private func placeholder(_ text: String) -> some View {
        Text(text)
            .font(.caption2)
            .foregroundStyle(.secondary)
    }
}

// MARK: - 共通部品

struct LoadingRow: View {
    var text: String? = nil
    var body: some View {
        HStack(spacing: 8) {
            ProgressView()
            Text(text ?? t("common_loading")).font(.footnote).foregroundStyle(.secondary)
        }
        .padding(.vertical, 8)
    }
}

struct ErrorText: View {
    let message: String?
    var body: some View {
        if let message, !message.isEmpty {
            Text(message)
                .font(.footnote)
                .foregroundStyle(.red)
        }
    }
}

/// 旅程サムネイル(16:9) + 右下に旅費を重ねる（Android `TripPlanThumbnail` 相当）。
struct TripPlanThumbnail: View {
    let app: AppState
    let planId: String?
    let thumbnailId: String?
    let identityID: String?
    let expenses: Int?
    let expensesUnit: String?
    let contentDescription: String?

    private var key: String? {
        if let planId, !planId.isEmpty, let thumbnailId, !thumbnailId.isEmpty {
            return "\(planId)/\(thumbnailId)"
        }
        return nil
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            S3ImageView(app: app, key: key, identityID: identityID, contentDescription: contentDescription)
                .aspectRatio(16.0 / 9.0, contentMode: .fit)
            if let expenses, expenses > 0 {
                Text(expensesLabel(expenses, expensesUnit))
                    .font(.caption2)
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2)
                    .background(Color.black.opacity(0.6))
                    .clipShape(RoundedRectangle(cornerRadius: 4))
                    .padding(8)
            }
        }
    }

    @MainActor
    private func expensesLabel(_ expenses: Int, _ unit: String?) -> String {
        let u = unit ?? ""
        let prefix = expenses == 5000 ? "～" : ""
        let suffix = expenses == 100000 ? "～" : ""
        let formatted = NumberFormatter.localizedString(from: NSNumber(value: expenses), number: .decimal)
        return t("expenses_per_person", "\(prefix)\(u)\(formatted)\(suffix)")
    }
}

/// 空白のみ（または nil）なら nil を返す（Android `takeIf { it.isNotBlank() }` 相当）。
private func nonBlank(_ s: String?) -> String? {
    guard let s, !s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return nil }
    return s
}

/// 旅程カード。タイムライン/検索結果/いいね一覧などで共通（Android `PlanOverviewCard` 相当）。
struct PlanOverviewCard: View {
    let app: AppState
    let plan: TripPlanOverview

    var body: some View {
        Button {
            app.navigate(.tripDetail(
                username: plan.username ?? "",
                tripPlanID: plan.tripPlanID ?? "",
                accessCode: plan.accessCode,
            ))
        } label: {
            VStack(alignment: .leading, spacing: 0) {
                TripPlanThumbnail(
                    app: app,
                    planId: plan.tripPlanID,
                    thumbnailId: plan.tripPlanThumbnailID,
                    identityID: plan.identityID,
                    expenses: plan.tripExpenses,
                    expensesUnit: plan.tripExpensesUnit,
                    contentDescription: plan.tripPlanName,
                )
                VStack(alignment: .leading, spacing: 4) {
                    Text(plan.tripPlanName ?? t("common_untitled_trip"))
                        .font(.headline)
                        .lineLimit(2)
                    Text(t("plan_by", nonBlank(plan.displayName) ?? nonBlank(plan.username) ?? t("plan_unknown")))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                    if let tags = plan.tripPlanTags, !tags.isEmpty {
                        Text(tags.map { "#\(CountryNames.displayForTag($0))" }.joined(separator: " "))
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                    }
                    if let desc = plan.description, !desc.isEmpty {
                        Text(desc)
                            .font(.footnote)
                            .lineLimit(3)
                    }
                    Text(t("plan_stats", plan.likedCount ?? 0, plan.quotedCount ?? 0, plan.views ?? 0))
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(12)
            }
            .background(Theme.surfaceLight)
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
        .buttonStyle(.plain)
        // UI テスト（審査提出用の操作録画）が旅程カードを特定できるようにする。
        .accessibilityIdentifier("planCard")
    }
}

/// 地点のサムネイル(16:9)。右下に「N枚」を重ね、タップで拡大表示（Android `SpotThumbnail` 相当）。
struct SpotThumbnail: View {
    let app: AppState
    let planId: String?
    let identityID: String?
    let name: String?
    let thumbnailID: String?
    let photoIDs: [String]?
    let onClick: () -> Void

    private var count: Int {
        let n = photoIDs?.count ?? 0
        if n > 0 { return n }
        return (thumbnailID?.isEmpty == false) ? 1 : 0
    }

    private var key: String? {
        if let planId, !planId.isEmpty, let thumbnailID, !thumbnailID.isEmpty {
            return "\(planId)/\(thumbnailID)"
        }
        return nil
    }

    var body: some View {
        Button {
            if count > 0 { onClick() }
        } label: {
            ZStack(alignment: .bottomTrailing) {
                S3ImageView(app: app, key: key, identityID: identityID, contentDescription: name)
                    .aspectRatio(16.0 / 9.0, contentMode: .fit)
                if count > 0 {
                    HStack(spacing: 4) {
                        Image(systemName: "plus.magnifyingglass").font(.caption2)
                        Text(t("photos_count", count)).font(.caption2)
                    }
                    .foregroundStyle(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2)
                    .background(Color.black.opacity(0.6))
                    .clipShape(RoundedRectangle(cornerRadius: 4))
                    .padding(8)
                }
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 日付/時刻入力

/// 日付入力欄（"YYYY-MM-DD"。カレンダーで選択）。
struct DatePickerField: View {
    let label: String
    let value: String
    let onValueChange: (String) -> Void
    var enabled: Bool = true

    var body: some View {
        HStack {
            Text(label).foregroundStyle(.secondary)
            Spacer()
            DatePicker(
                "",
                selection: Binding(
                    get: { isoDateFormatter.date(from: value) ?? Date() },
                    set: { onValueChange(isoDateFormatter.string(from: $0)) },
                ),
                displayedComponents: .date,
            )
            .labelsHidden()
            .disabled(!enabled)
            .environment(\.timeZone, TimeZone(identifier: "UTC") ?? .current)
        }
    }
}

/// 時刻入力欄（"HH:mm"。タイムピッカーで選択）。
struct TimePickerField: View {
    let label: String
    let value: String
    let onValueChange: (String) -> Void
    var enabled: Bool = true

    var body: some View {
        HStack {
            Text(label).foregroundStyle(.secondary)
            Spacer()
            DatePicker(
                "",
                selection: Binding(
                    get: { timeFormatter.date(from: value.isEmpty ? "09:00" : value) ?? Date() },
                    set: { onValueChange(timeFormatter.string(from: $0)) },
                ),
                displayedComponents: .hourAndMinute,
            )
            .labelsHidden()
            .disabled(!enabled)
        }
    }
}

// MARK: - 写真の拡大表示

/// 写真の拡大表示。左右スワイプと「前へ/次へ」で切替（Android `EnlargePhotoDialog` 相当）。
/// ダブルタップまたはピンチ(2本指)で拡大、拡大中はドラッグで移動できる。
struct EnlargePhotosView: View {
    let app: AppState
    let planId: String?
    let identityID: String?
    let photoIDs: [String]
    let title: String?
    let initialIndex: Int
    let onClose: () -> Void

    @State private var current: Int = 0

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if !photoIDs.isEmpty {
                TabView(selection: $current) {
                    ForEach(Array(photoIDs.enumerated()), id: \.offset) { index, photoId in
                        ZoomablePhotoView(
                            app: app,
                            key: planId.map { "\($0)/\(photoId)" },
                            identityID: identityID,
                            title: title,
                        )
                        .tag(index)
                    }
                }
                .tabViewStyle(.page(indexDisplayMode: .never))
            }

            VStack {
                HStack(spacing: 8) {
                    Button(action: onClose) {
                        Image(systemName: "xmark")
                            .font(.system(size: 20, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    Text(headerText).foregroundStyle(.white).font(.subheadline.weight(.semibold))
                    Spacer()
                }
                .padding(.horizontal, 12)
                .padding(.top, 8)
                Spacer()
                if photoIDs.count > 1 {
                    HStack {
                        Button(t("common_prev")) { current = (current - 1 + photoIDs.count) % photoIDs.count }
                            .foregroundStyle(.white)
                        Spacer()
                        Button(t("common_next")) { current = (current + 1) % photoIDs.count }
                            .foregroundStyle(.white)
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 24)
                }
            }
        }
        .onAppear { current = min(max(initialIndex, 0), max(photoIDs.count - 1, 0)) }
    }

    private var headerText: String {
        var parts: [String] = []
        if let title, !title.isEmpty { parts.append(title) }
        if photoIDs.count > 1 { parts.append("\(current + 1) / \(photoIDs.count)") }
        return parts.joined(separator: "  ")
    }
}

/// ピンチ/ダブルタップで拡大し、拡大中はドラッグで移動できる画像。
/// 拡大中は透明オーバーレイでドラッグを捕捉し、ページャの左右スワイプを抑止する
/// （Android 版の `userScrollEnabled = !pageZoomed` 相当）。
private struct ZoomablePhotoView: View {
    let app: AppState
    let key: String?
    let identityID: String?
    let title: String?

    @State private var scale: CGFloat = 1
    @State private var baseScale: CGFloat = 1
    @State private var offset: CGSize = .zero
    @State private var baseOffset: CGSize = .zero

    private let maxScale: CGFloat = 5

    private var isZoomed: Bool { scale > 1.01 }

    private var magnifyGesture: some Gesture {
        MagnifyGesture()
            .onChanged { value in
                scale = min(max(baseScale * value.magnification, 1), maxScale)
            }
            .onEnded { _ in
                baseScale = scale
                if scale <= 1.01 { resetZoom() }
            }
    }

    var body: some View {
        ZStack {
            S3ImageView(
                app: app,
                key: key,
                identityID: identityID,
                contentDescription: title,
                contentMode: .fit,
                background: .black,
                fill: false,
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .scaleEffect(scale)
            .offset(offset)
            .simultaneousGesture(magnifyGesture)
            .onTapGesture(count: 2) { toggleZoom() }

            if isZoomed {
                Color.clear
                    .contentShape(Rectangle())
                    .simultaneousGesture(magnifyGesture)
                    .gesture(
                        DragGesture()
                            .onChanged { value in
                                offset = CGSize(
                                    width: baseOffset.width + value.translation.width,
                                    height: baseOffset.height + value.translation.height
                                )
                            }
                            .onEnded { _ in baseOffset = offset }
                    )
                    .onTapGesture(count: 2) { toggleZoom() }
            }
        }
    }

    private func toggleZoom() {
        withAnimation(.easeInOut(duration: 0.2)) {
            if isZoomed {
                resetZoom()
            } else {
                scale = 2.5
                baseScale = 2.5
            }
        }
    }

    private func resetZoom() {
        scale = 1
        baseScale = 1
        offset = .zero
        baseOffset = .zero
    }
}

// MARK: - 交通手段ラベル（Android Constant transportationIcons 相当）

let transportationLabels: [String: String] = [
    "walk": "徒歩",
    "train": "電車",
    "bus": "バス",
    "bicycle": "自転車",
    "motorcycle": "バイク",
    "car": "車",
    "airplane": "飛行機",
    "ship": "船",
    "ropeway": "ロープウェイ",
]

@MainActor
func transportationLabel(_ key: String?) -> String {
    guard let key, !key.isEmpty else { return "" }
    let i18nKey = "transport_\(key)"
    let translated = t(i18nKey)
    return translated == i18nKey ? (transportationLabels[key] ?? key) : translated
}

// MARK: - シンプルな確認ダイアログ等の共通修飾

extension View {
    /// 押すとアラートを出す補助（必要な画面で使う）。
    func alertMessage(_ message: String?, isPresented: Binding<Bool>) -> some View {
        alert("tripqot", isPresented: isPresented) {
            Button(t("common_ok"), role: .cancel) {}
        } message: {
            Text(message ?? "")
        }
    }
}
