import Foundation

/// 旅程詳細・ルート概要の端末キャッシュ。
/// 起動・再表示時はキャッシュを先に出し、バックグラウンドで最新化する。
/// 保存から [ttlMillis](2週間)を超えたファイルは削除する。
/// Android 版 `data/TripLocalCache.kt` を `FileManager` + Codable で移植したもの。
enum TripLocalCache {

    private static let detailDirName = "trip_detail_cache"
    private static let mapDirName = "trip_route_map_cache"
    private static let transDirName = "trip_translation_cache"
    /// 2週間(ミリ秒)
    private static let ttlMillis: Int64 = 14 * 24 * 60 * 60 * 1000
    /// ファイル名の最大長
    private static let maxFileLength = 120

    // MARK: - 公開 API

    /// 旅程詳細キャッシュ。
    struct DetailPayload: Codable, Sendable {
        var savedAt: Int64 = nowMillis()
        var plan: TripPlan?
    }

    /// 指定言語へ翻訳済みの旅程キャッシュ。
    struct TranslationPayload: Codable, Sendable {
        var savedAt: Int64 = nowMillis()
        var lang: String?
        var plan: TripPlan?
    }

    /// ルート地図上の 1 地点。
    struct MapPointPayload: Codable, Sendable {
        var label: String = ""
        var lat: Double = 0
        var lng: Double = 0
        var dayIndex: Int = 0
    }

    /// ルート地図キャッシュ本体。
    struct MapPayload: Codable, Sendable {
        var savedAt: Int64
        var planUpdatedOn: String?
        var points: [MapPointPayload]
    }

    /// 詳細キャッシュを読み込む(期限切れは削除して nil)。
    static func loadDetail(owner: String, planId: String) -> TripPlan? {
        prune()
        guard let file = detailFile(owner: owner, planId: planId),
              FileManager.default.fileExists(atPath: file.path),
              let data = try? Data(contentsOf: file),
              let payload = try? SafeJson.decoder.decode(DetailPayload.self, from: data) else {
            return nil
        }
        if isExpired(payload.savedAt) {
            try? FileManager.default.removeItem(at: file)
            return nil
        }
        return payload.plan
    }

    /// 詳細キャッシュを保存する。
    static func saveDetail(plan: TripPlan) {
        guard let owner = plan.username, !owner.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let planId = plan.tripPlanID, !planId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let file = detailFile(owner: owner, planId: planId) else {
            return
        }
        do {
            let data = try SafeJson.encoder.encode(DetailPayload(savedAt: nowMillis(), plan: plan))
            try data.write(to: file, options: .atomic)
            prune()
        } catch {
            // 保存失敗は無視する
        }
    }

    /// 指定言語へ翻訳済みの旅程を読み込む。言語不一致・期限切れは nil を返す。
    static func loadTranslation(owner: String, planId: String, lang: String) -> TripPlan? {
        prune()
        guard let file = transFile(owner: owner, planId: planId, lang: lang),
              FileManager.default.fileExists(atPath: file.path),
              let data = try? Data(contentsOf: file),
              let payload = try? SafeJson.decoder.decode(TranslationPayload.self, from: data) else {
            return nil
        }
        if isExpired(payload.savedAt) {
            try? FileManager.default.removeItem(at: file)
            return nil
        }
        if payload.lang != lang { return nil }
        return payload.plan
    }

    /// 指定言語へ翻訳済みの旅程を保存する。
    static func saveTranslation(owner: String, planId: String, lang: String, plan: TripPlan) {
        guard !owner.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !planId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              !lang.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let file = transFile(owner: owner, planId: planId, lang: lang) else {
            return
        }
        do {
            let data = try SafeJson.encoder.encode(
                TranslationPayload(savedAt: nowMillis(), lang: lang, plan: plan)
            )
            try data.write(to: file, options: .atomic)
            prune()
        } catch {
            // 保存失敗は無視する
        }
    }

    /// ルート地図キャッシュを読み込む。旅程更新日時が一致しない場合は無効とみなす。
    static func loadMapPoints(planId: String, planUpdatedOn: String?) -> [MapPointPayload]? {
        prune()
        guard let file = mapFile(planId: planId),
              FileManager.default.fileExists(atPath: file.path),
              let data = try? Data(contentsOf: file),
              let payload = try? SafeJson.decoder.decode(MapPayload.self, from: data) else {
            return nil
        }
        if isExpired(payload.savedAt) {
            try? FileManager.default.removeItem(at: file)
            return nil
        }
        // 旅程が更新されていたらキャッシュ無効
        if payload.planUpdatedOn != planUpdatedOn { return nil }
        if payload.points.isEmpty { return nil }
        return payload.points
    }

    /// ルート地図キャッシュを保存する。
    static func saveMapPoints(planId: String, planUpdatedOn: String?, points: [MapPointPayload]) {
        guard !planId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, !points.isEmpty,
              let file = mapFile(planId: planId) else {
            return
        }
        do {
            let data = try SafeJson.encoder.encode(MapPayload(
                savedAt: nowMillis(),
                planUpdatedOn: planUpdatedOn,
                points: points
            ))
            try data.write(to: file, options: .atomic)
            prune()
        } catch {
            // 保存失敗は無視する
        }
    }

    /// 指定旅程のルート地図キャッシュを破棄する。
    static func invalidateMap(planId: String) {
        guard !planId.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
              let file = mapFile(planId: planId) else {
            return
        }
        try? FileManager.default.removeItem(at: file)
    }

    /// 2週間より古いキャッシュを削除する。
    static func prune() {
        let now = nowMillis()
        pruneDir(subdirectory(detailDirName), now: now)
        pruneDir(subdirectory(mapDirName), now: now)
        pruneDir(subdirectory(transDirName), now: now)
    }

    // MARK: - 内部処理

    private static func pruneDir(_ dir: URL?, now: Int64) {
        guard let dir else { return }
        let fm = FileManager.default
        guard let files = try? fm.contentsOfDirectory(
            at: dir,
            includingPropertiesForKeys: [.isRegularFileKey, .contentModificationDateKey],
            options: [.skipsHiddenFiles]
        ) else {
            return
        }
        for file in files {
            do {
                let values = try file.resourceValues(forKeys: [.isRegularFileKey, .contentModificationDateKey])
                guard values.isRegularFile == true else { continue }
                // ファイル更新時刻でも TTL 判定(破損 JSON も掃除)
                if let modified = values.contentModificationDate,
                   now - Int64(modified.timeIntervalSince1970 * 1000) > ttlMillis {
                    try? fm.removeItem(at: file)
                    continue
                }
                guard let data = try? Data(contentsOf: file) else { continue }
                let text = String(data: data, encoding: .utf8) ?? ""
                if text.contains("\"savedAt\"") {
                    if let probe = try? SafeJson.decoder.decode(SavedAtProbe.self, from: data),
                       let savedAt = probe.savedAt {
                        if isExpired(savedAt, now: now) {
                            try? fm.removeItem(at: file)
                        }
                    } else {
                        // 破損とみなして削除
                        try? fm.removeItem(at: file)
                    }
                }
            } catch {
                try? fm.removeItem(at: file)
            }
        }
    }

    private static func isExpired(_ savedAt: Int64, now: Int64 = nowMillis()) -> Bool {
        now - savedAt > ttlMillis
    }

    private static func detailFile(owner: String, planId: String) -> URL? {
        subdirectory(detailDirName)?.appendingPathComponent(detailFileName(owner: owner, planId: planId))
    }

    private static func mapFile(planId: String) -> URL? {
        subdirectory(mapDirName)?.appendingPathComponent(mapFileName(planId: planId))
    }

    private static func transFile(owner: String, planId: String, lang: String) -> URL? {
        subdirectory(transDirName)?.appendingPathComponent(transFileName(owner: owner, planId: planId, lang: lang))
    }

    private static func subdirectory(_ name: String) -> URL? {
        guard let root = cacheRootDirectory() else { return nil }
        let fm = FileManager.default
        let dir = root.appendingPathComponent(name, isDirectory: true)
        if !fm.fileExists(atPath: dir.path) {
            try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        }
        return dir
    }

    private static func detailFileName(owner: String, planId: String) -> String {
        "\(safe(owner))__\(safe(planId)).json"
    }

    private static func mapFileName(planId: String) -> String {
        "\(safe(planId)).json"
    }

    private static func transFileName(owner: String, planId: String, lang: String) -> String {
        "\(safe(owner))__\(safe(planId))__\(safe(lang)).json"
    }

    /// ファイル名に使えない文字を `_` に置換し最大 120 文字に切り詰める。
    private static func safe(_ s: String) -> String {
        let replaced = s.replacingOccurrences(
            of: "[^A-Za-z0-9._-]",
            with: "_",
            options: .regularExpression
        )
        return String(replaced.prefix(maxFileLength))
    }

    private struct SavedAtProbe: Codable {
        var savedAt: Int64?
    }
}

/// 現在時刻(ミリ秒)。Android の `System.currentTimeMillis()` 相当。
private func nowMillis() -> Int64 {
    Int64((Date().timeIntervalSince1970 * 1000).rounded())
}

/// Application Support 配下の tripqot キャッシュ用ディレクトリ(無ければ作成)。
private func cacheRootDirectory() -> URL? {
    let fm = FileManager.default
    guard let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else {
        return nil
    }
    let dir = base.appendingPathComponent("tripqot", isDirectory: true)
    if !fm.fileExists(atPath: dir.path) {
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
    }
    return dir
}
