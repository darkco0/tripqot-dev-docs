import Foundation
import UIKit

/// 旅程ルート1行(画像・動画は含めない)。Android 版 `ui/TripExport.kt` の `TripExportRow` 相当。
struct TripExportRow {
    let dayLabel: String
    let name: String
    let arrival: String
    let departure: String
    let transport: String
    let address: String
    let nearestStation: String
    let hours: String
    let note: String
}

/// 旅程からエクスポート用のルート行を作る（Android `buildTripExportRows` 相当）。
func buildTripExportRows(_ plan: TripPlan) -> [TripExportRow] {
    var rows: [TripExportRow] = []
    for (ri, route) in (plan.routes ?? []).enumerated() {
        for spot in route.spots ?? [] {
            let hours = [spot.businessHourOpen, spot.businessHourClose]
                .compactMap { $0 }
                .filter { !$0.isBlank }
                .joined(separator: "-")
            let transport = [spot.transportation, spot.transportationNote]
                .compactMap { $0 }
                .filter { !$0.isBlank }
                .joined(separator: " ")
            rows.append(
                TripExportRow(
                    dayLabel: "\(ri + 1)日目",
                    name: spot.name ?? "",
                    arrival: spot.arrivalTime ?? "",
                    departure: spot.departureTime ?? "",
                    transport: transport,
                    address: spot.address ?? "",
                    nearestStation: spot.nearestStation ?? "",
                    hours: hours,
                    note: (spot.note ?? "").replacingOccurrences(of: "\n", with: " ")
                )
            )
        }
    }
    return rows
}

private func tripExportSafeFileName(_ name: String) -> String {
    let replaced = name.replacingOccurrences(
        of: #"[\\/:*?"<>|]"#,
        with: "_",
        options: .regularExpression
    )
    return replaced.isEmpty ? "tripqot" : replaced
}

/// Excel 互換の CSV(UTF-8 BOM 付き)文字列を作る。
func tripPlanCSVString(_ plan: TripPlan) -> String {
    let rows = buildTripExportRows(plan)
    var sb = "\u{FEFF}"
    sb += "日,地点名,到着,出発,交通,住所,最寄り駅,営業時間,メモ\n"
    func q(_ s: String) -> String { "\"" + s.replacingOccurrences(of: "\"", with: "\"\"") + "\"" }
    for r in rows {
        sb += [r.dayLabel, r.name, r.arrival, r.departure, r.transport,
               r.address, r.nearestStation, r.hours, r.note]
            .map(q)
            .joined(separator: ",")
        sb += "\n"
    }
    return sb
}

/// CSV を一時ファイルへ書き出し、共有可能な URL を返す（失敗時 nil）。
func writeTripCSVFile(_ plan: TripPlan) -> URL? {
    let name = "\(tripExportSafeFileName(plan.tripPlanName ?? "trip"))-route.csv"
    let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
    do {
        try tripPlanCSVString(plan).write(to: url, atomically: true, encoding: .utf8)
        return url
    } catch {
        return nil
    }
}

/// ルート一覧の PDF を一時ファイルへ書き出し、共有可能な URL を返す（失敗時 nil）。
func writeTripPDFFile(_ plan: TripPlan) -> URL? {
    let rows = buildTripExportRows(plan)
    let pageRect = CGRect(x: 0, y: 0, width: 595, height: 842)
    let renderer = UIGraphicsPDFRenderer(bounds: pageRect)
    let title = plan.tripPlanName ?? "旅程"
    let titleFont = UIFont.boldSystemFont(ofSize: 14)
    let bodyFont = UIFont.systemFont(ofSize: 10)
    let data = renderer.pdfData { ctx in
        var y: CGFloat = 40
        func drawHeader() {
            (title as NSString).draw(
                at: CGPoint(x: 40, y: y),
                withAttributes: [.font: titleFont]
            )
            y += 22
            ("ルートのみ（画像・動画なし）" as NSString).draw(
                at: CGPoint(x: 40, y: y),
                withAttributes: [.font: bodyFont]
            )
            y += 18
        }
        ctx.beginPage()
        drawHeader()
        for r in rows {
            let line = "\(r.dayLabel) | \(r.name) | \(r.arrival)-\(r.departure) | \(r.transport)"
            let others = [r.address, r.nearestStation, r.hours, r.note]
                .filter { !$0.isBlank }
                .joined(separator: " / ")
            if y > 800 {
                ctx.beginPage()
                y = 40
                drawHeader()
            }
            (String(line.prefix(90)) as NSString).draw(
                at: CGPoint(x: 40, y: y),
                withAttributes: [.font: bodyFont]
            )
            y += 14
            if !others.isEmpty {
                (String(others.prefix(95)) as NSString).draw(
                    at: CGPoint(x: 48, y: y),
                    withAttributes: [.font: bodyFont]
                )
                y += 14
            }
            y += 4
        }
    }
    let name = "\(tripExportSafeFileName(plan.tripPlanName ?? "trip"))-route.pdf"
    let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
    do {
        try data.write(to: url)
        return url
    } catch {
        return nil
    }
}

private extension String {
    var isBlank: Bool { trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
}
