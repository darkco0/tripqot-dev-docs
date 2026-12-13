import SwiftUI

/// Web 版の「ルート」相当。Android 版 `ui/TripRouteOverviewMap.kt` と同一仕様。
/// 折りたたみで地点一覧を表示し、Google マップのルート(Timeline 風の複数経由)へ渡す。
struct TripRouteOverviewMap: View {
    let plan: TripPlan

    @State private var expanded = false

    private var stops: [RouteStop] { collectRouteStops(plan) }

    var body: some View {
        let stops = self.stops
        if !stops.isEmpty {
            VStack(alignment: .leading, spacing: 6) {
                Button {
                    expanded.toggle()
                } label: {
                    HStack(spacing: 0) {
                        Text("ルート").font(.subheadline.weight(.bold))
                        Spacer()
                        Text("\(stops.count)地点")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .padding(.trailing, 4)
                        Image(systemName: expanded ? "chevron.up" : "chevron.down")
                            .font(.caption)
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .padding(.vertical, 2)

                if expanded {
                    VStack(alignment: .leading, spacing: 4) {
                        ForEach(Array(stops.enumerated()), id: \.offset) { index, stop in
                            Text(stopText(index: index, stop: stop))
                                .font(.footnote)
                                .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }

                Button {
                    openGoogleMapsTimeline(stops)
                } label: {
                    Text("Googleマップで開く")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func stopText(index: Int, stop: RouteStop) -> String {
        var s = "\(index + 1). "
        if !stop.dayLabel.isEmpty { s += "\(stop.dayLabel) " }
        s += stop.label
        return s
    }
}

private struct RouteStop {
    let label: String
    let query: String
    let dayLabel: String
}

/// 訪問順の地点。写真由来の住所ではなく、地点(ノード)の名称をそのまま使う。
private func collectRouteStops(_ plan: TripPlan) -> [RouteStop] {
    var out: [RouteStop] = []
    guard let routes = plan.routes else { return out }
    for (dayIndex, route) in routes.enumerated() {
        let dayLabel = "\(dayIndex + 1)日目"
        for spot in route.spots ?? [] {
            let name = (spot.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let type = spot.spotType ?? ""
            if name.isEmpty { continue }
            if type == "home" { continue }
            // 自宅・仮地点・ホテル・宿泊施設など、場所を特定できない地点はルート概要から除外
            if excludedNameKeywords.contains(where: { name.contains($0) }) { continue }
            out.append(RouteStop(label: name, query: name, dayLabel: dayLabel))
            if out.count >= maxRouteStops { return out }
        }
    }
    return out
}

/// ルート概要から除外する、場所を特定できない地点名のキーワード。
private let excludedNameKeywords = ["自宅", "仮地点", "ホテル", "宿泊施設"]

/// Google マップの複数経由ルートを開く(Timeline 風の行程表示)。
/// 地点(ノード)の名称を origin・waypoints・destination に渡す。
private func openGoogleMapsTimeline(_ stops: [RouteStop]) {
    guard !stops.isEmpty else { return }
    if stops.count == 1 {
        let q = percentEncode(stops[0].query)
        openURLString("https://www.google.com/maps/search/?api=1&query=\(q)")
        return
    }
    let origin = percentEncode(stops[0].query)
    let dest = percentEncode(stops[stops.count - 1].query)
    // 起点・終点は必ず含め、中間地点から最大6件を均等に選んで経由地にする
    let middle = stops.count > 2 ? Array(stops[1..<(stops.count - 1)]) : []
    let waypoints = selectWaypoints(middle, max: maxRouteWaypoints)
        .map { $0.query }
        .joined(separator: "|")
    var uri = "https://www.google.com/maps/dir/?api=1"
    uri += "&origin=\(origin)"
    uri += "&destination=\(dest)"
    uri += "&travelmode=driving"
    if !waypoints.isEmpty {
        uri += "&waypoints=\(percentEncode(waypoints))"
    }
    openURLString(uri)
}

/// 中間地点から最大 [max] 件を均等に間引いて選ぶ（件数が少なければそのまま全件）。
private func selectWaypoints(_ stops: [RouteStop], max: Int) -> [RouteStop] {
    if stops.count <= max { return stops }
    var indices: [Int] = []
    for i in 0..<max {
        indices.append(Int((Int64(i + 1) * Int64(stops.count)) / Int64(max + 1)))
    }
    var seen = Set<Int>()
    var result: [RouteStop] = []
    for idx in indices where !seen.contains(idx) {
        seen.insert(idx)
        let clamped = min(Swift.max(idx, 0), stops.count - 1)
        result.append(stops[clamped])
    }
    return result
}

/// URL クエリ用のパーセントエンコード（Kotlin `URLEncoder.encode(s, "UTF-8")` 相当）。
private func percentEncode(_ value: String) -> String {
    var allowed = CharacterSet.alphanumerics
    allowed.insert(charactersIn: "-._~")
    return value.addingPercentEncoding(withAllowedCharacters: allowed) ?? value
}

private let maxRouteStops = 20
private let maxRouteWaypoints = 6
