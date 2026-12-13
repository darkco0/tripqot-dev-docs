import Foundation

/// ホーム一覧の端末キャッシュ(並び順ごと)。
/// 起動・タブ切替直後はキャッシュを先に表示し、ネットワーク取得後に差し替える。
/// Android 版 `data/PlansCache.kt` を `FileManager` + Codable で移植したもの。
enum PlansCache {

    /// 現行キャッシュファイル名
    private static let fileName = "home_plans_cache_v2.json"
    /// 旧単一キャッシュ(移行用)
    private static let legacyFileName = "home_plans_cache.json"
    /// 保持する並び順(orderBy)の最大数
    private static let maxOrders = 4

    // MARK: - 公開 API

    /// ホーム一覧キャッシュの 1 エントリ。
    struct PlansCachePayload: Codable, Sendable {
        var orderBy: String = "firstPublishedOn"
        var plans: [TripPlanOverview] = []
        var total: Int = 0
        var page: Int = 1
    }

    /// 指定した並び順のキャッシュを読み込む(無ければ nil)。
    static func load(orderBy: String) -> PlansCachePayload? {
        migrateLegacyIfNeeded()
        guard let file = cacheFileURL(),
              FileManager.default.fileExists(atPath: file.path),
              let data = try? Data(contentsOf: file),
              let raw = try? SafeJson.decoder.decode(RawStore.self, from: data),
              let byOrder = raw.byOrder else {
            return nil
        }
        let entry: RawEntry?
        if let exact = byOrder[orderBy] {
            entry = exact
        } else {
            entry = byOrder.first { $0.key.caseInsensitiveCompare(orderBy) == .orderedSame }?.value
        }
        guard let entry else { return nil }

        let deduped = dedupe(entry.plans ?? [])
        if deduped.isEmpty { return nil }
        return PlansCachePayload(
            orderBy: orderBy,
            plans: deduped,
            total: entry.total ?? deduped.count,
            page: max(entry.page ?? 1, 1)
        )
    }

    /// 指定した並び順のキャッシュを保存する。直近 4 並び順だけ保持する。
    static func save(orderBy: String, plans: [TripPlanOverview], total: Int, page: Int) {
        guard !plans.isEmpty,
              !orderBy.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return
        }
        migrateLegacyIfNeeded()

        var store: [String: PlansCachePayload] = [:]
        var order: [String] = []
        func put(_ key: String, _ payload: PlansCachePayload) {
            if store[key] == nil { order.append(key) }
            store[key] = payload
        }

        if let file = cacheFileURL(), let data = try? Data(contentsOf: file),
           let raw = try? SafeJson.decoder.decode(RawStore.self, from: data),
           let byOrder = raw.byOrder {
            for (key, entry) in byOrder {
                let list = entry.plans ?? []
                if list.isEmpty { continue }
                put(key, PlansCachePayload(
                    orderBy: key,
                    plans: dedupe(list),
                    total: entry.total ?? list.count,
                    page: entry.page ?? 1
                ))
            }
        }
        put(orderBy, PlansCachePayload(
            orderBy: orderBy,
            plans: dedupe(plans),
            total: total,
            page: page
        ))
        // 直近 4 並び順だけ保持(現在の orderBy は必ず残す)
        while order.count > maxOrders {
            guard let idx = order.firstIndex(where: { $0 != orderBy }) else { break }
            let key = order.remove(at: idx)
            store.removeValue(forKey: key)
        }

        guard let file = cacheFileURL() else { return }
        do {
            let data = try SafeJson.encoder.encode(CacheStore(byOrder: store))
            try writeAtomically(data, to: file)
        } catch {
            // キャッシュ保存の失敗は無視する
        }
    }

    // MARK: - 内部処理

    /// 一時ファイル経由で原子的に書き込む(Android 版の temp → rename 相当)。
    private static func writeAtomically(_ data: Data, to file: URL) throws {
        let fm = FileManager.default
        let tmp = file.deletingLastPathComponent()
            .appendingPathComponent(file.lastPathComponent + ".tmp")
        try data.write(to: tmp, options: .atomic)
        do {
            if fm.fileExists(atPath: file.path) {
                _ = try fm.replaceItemAt(file, withItemAt: tmp)
            } else {
                try fm.moveItem(at: tmp, to: file)
            }
        } catch {
            // 置換に失敗したら本体へ直接書いて一時ファイルを掃除する
            try data.write(to: file, options: .atomic)
            try? fm.removeItem(at: tmp)
        }
    }

    /// `tripPlanID`(空でなければ)または `username:tripPlanName:hash` で重複排除する。
    private static func dedupe(_ plans: [TripPlanOverview]) -> [TripPlanOverview] {
        var seen = Set<String>()
        var result: [TripPlanOverview] = []
        for plan in plans {
            let key: String
            if let id = plan.tripPlanID, !id.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                key = id
            } else {
                key = "\(plan.username ?? ""):\(plan.tripPlanName ?? ""):\(plan.hashValue)"
            }
            if seen.insert(key).inserted { result.append(plan) }
        }
        return result
    }

    /// v1 単一ファイルがあれば v2 へ取り込み、旧ファイルを消す。
    private static func migrateLegacyIfNeeded() {
        guard let root = cacheRootDirectory() else { return }
        let legacy = root.appendingPathComponent(legacyFileName)
        guard FileManager.default.fileExists(atPath: legacy.path) else { return }

        let data = try? Data(contentsOf: legacy)
        // 再帰を防ぐため、読み込み後ただちに旧ファイルを削除する
        try? FileManager.default.removeItem(at: legacy)

        guard let data,
              let payload = try? SafeJson.decoder.decode(LegacyPayload.self, from: data) else {
            return
        }
        let plans = payload.plans ?? []
        if plans.isEmpty { return }
        let orderBy = (payload.orderBy?.isEmpty == false) ? payload.orderBy! : "firstPublishedOn"
        save(orderBy: orderBy, plans: dedupe(plans), total: payload.total ?? 0, page: payload.page ?? 1)
    }

    private static func cacheFileURL() -> URL? {
        cacheRootDirectory()?.appendingPathComponent(fileName)
    }

    // MARK: - 読み取り専用の緩和表現

    /// 並び順ごとのキャッシュ本体(JSON ルート)。
    private struct CacheStore: Codable {
        var byOrder: [String: PlansCachePayload]
    }

    /// 読み取り時に欠損を許容するための緩和表現。
    private struct RawStore: Codable {
        var byOrder: [String: RawEntry]?
    }

    private struct RawEntry: Codable {
        var plans: [TripPlanOverview]?
        var total: Int?
        var page: Int?
    }

    /// 旧単一ファイルの緩和表現。
    private struct LegacyPayload: Codable {
        var orderBy: String?
        var plans: [TripPlanOverview]?
        var total: Int?
        var page: Int?
    }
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
