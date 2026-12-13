import Foundation

// 写真からの旅程クイック作成を扱う AppState 拡張。
// Android 版 `ui/AppViewModel.kt` の該当メソッド群を忠実に移植したもの。
//
// 注: `daysTag` / `isValidDate` / `buildRoutes` / `emptyRoute` は
// 旅程作成（AppState+Detail.swift）からも参照されるため internal で公開する。

/// クイック作成で作る旅行メタ情報（Android の `QuickTripMeta` 相当）。
private struct QuickTripMeta {
    let description: String
    let tags: [String]
}

/// nil または空白のみかどうか（Kotlin の `isNullOrBlank()` 相当）。
private func isBlank(_ s: String?) -> Bool {
    guard let s else { return true }
    return s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
}

/// 空白でなければ元の文字列を返す（Kotlin の `takeIf { it.isNotBlank() }` 相当）。
private func nonBlank(_ s: String?) -> String? {
    isBlank(s) ? nil : s
}

/// 区切り文字より後ろを返す。見つからなければ空文字（Kotlin の `substringAfter` 相当）。
private func substringAfter(_ s: String, _ sep: String) -> String {
    guard let r = s.range(of: sep) else { return "" }
    return String(s[r.upperBound...])
}

/// 区切り文字より前を返す。見つからなければ元の文字列（Kotlin の `substringBefore` 相当）。
private func substringBefore(_ s: String, _ sep: String) -> String {
    guard let r = s.range(of: sep) else { return s }
    return String(s[..<r.lowerBound])
}

/// `yyyy-MM-dd` / `HH:mm` 用のフォーマッタ（Android SimpleDateFormat(Locale.US) 相当）。
private enum QuickDateFormatters {
    static let isoDate: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "yyyy-MM-dd"
        f.isLenient = false
        return f
    }()

    static let time: DateFormatter = {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.dateFormat = "HH:mm"
        return f
    }()
}

extension AppState {

    // MARK: - クイック作成（写真から旅程を生成）

    /// クイック作成の状態を初期状態に戻す（Android `clearQuickCreate`）。
    /// - Note: 非 async。`signOut` からも同期呼び出しされる。
    func clearQuickCreate() {
        quickCreateBusy = false
        quickCreateMessage = nil
        quickCreateProgress = 0
        quickCreateError = nil
        quickCreatedPlanId = nil
    }

    /// 作成済みの旅程を開く（完了カードの「旅程を見る」）。
    func openQuickCreatedPlan() {
        guard let user = username, let planId = quickCreatedPlanId else { return }
        clearQuickCreate()
        navigate(.tripDetail(username: user, tripPlanID: planId, accessCode: nil))
    }

    /// ギャラリーで選択した写真から旅程を生成し、完了後に自動的に非公開(private)で保存する。
    /// 作成中に画面を離れると処理は中断されるため、完了まで作成画面に留まる必要がある。
    ///
    /// 1) 写真を S3 へアップロード、2) EXIF(撮影日時・GPS)で日付ごとに地点をクラスタリング、
    /// 3) GPS が無い地点は AI が写真内容から場所を推定、4) 推定地点をネット検索で照合、
    /// 5) 旅程を非公開で保存する。
    ///
    /// - Parameter generateNote: 地点のメモ（旅行小記）を AI で自動生成するか。
    func startQuickCreateFromPhotos(inputs: [PhotoInput], generateNote: Bool = true) {
        guard let user = username else {
            quickCreateError = "旅程を作成するにはログインしてください"
            return
        }
        if inputs.isEmpty {
            quickCreateError = "写真を選択してください"
            return
        }
        if inputs.count > AppState.maxQuickCreatePhotos {
            quickCreateError =
                "一度に選べる写真は最大\(AppState.maxQuickCreatePhotos)枚です。" +
                "それ以上は作成後の旅程編集画面から追加できます。"
            return
        }
        let photos = inputs.map { QuickPhoto(id: repo.newId(), input: $0) }
        let sorted = photos.sorted { $0.effectiveDate < $1.effectiveDate }
        guard let firstPhoto = sorted.first, let lastPhoto = sorted.last else { return }
        let firstDate = dateOnly(firstPhoto.effectiveDate)
        let startAt = toDateString(firstDate)
        let month0 = Calendar.current.component(.month, from: firstDate) - 1
        var days = 0
        if sorted.count > 1 {
            let lastDate = dateOnly(lastPhoto.effectiveDate)
            days = Calendar.current.dateComponents([.day], from: firstDate, to: lastDate).day ?? 0
            if days > AppState.maxDayNum {
                quickCreateError =
                    "写真からの自動作成は最大\(AppState.maxDayNum)泊" +
                    "（\(AppState.maxDayNum + 1)日間）までの旅程に対応しています" +
                    "（\(startAt)〜\(toDateString(lastDate))）。" +
                    "期間が長い場合は写真を絞り込むか、作成後に旅程編集で日程を追加してください。"
                return
            }
        }

        clearQuickCreate()
        quickCreateBusy = true
        quickCreateMessage = "写真をアップロードしています…"
        quickCreateProgress = 0
        Task { @MainActor in
            defer { self.quickCreateBusy = false }
            do {
                let me = await self.ensureCurrentUserProfile()
                let planId = self.repo.newId()

                // 1) 写真を S3(protected) へアップロード
                for (i, photo) in photos.enumerated() {
                    _ = try await self.repo.uploadImage(
                        key: "\(planId)/\(photo.id)",
                        localFile: photo.input.file
                    )
                    self.quickCreateProgress = 0.20 * Float(i + 1) / Float(photos.count)
                }

                // 2) 写真から日程・地点を生成（GPS が無い地点は AI が画像内容から推定 → ネット検索で照合）
                self.quickCreateMessage = PhotoAiRecognizer.isConfigured
                    ? "AIが写真を解析し、ネット検索で地点を照合しています…"
                    : "写真から場所を判定しています…"
                let rc = await self.makeQuickRoutesFromPhoto(
                    planId: planId,
                    photos: sorted,
                    generateNote: generateNote,
                    onAiProgress: { done, total in
                        self.quickCreateProgress = 0.20 + 0.35 * Float(done) / Float(max(total, 1))
                    },
                    onVerifyProgress: { done, total in
                        self.quickCreateProgress = 0.55 + 0.25 * Float(done) / Float(max(total, 1))
                    },
                    onProgress: { idx, total in
                        self.quickCreateProgress = 0.80 + 0.17 * Float(idx + 1) / Float(max(total, 1))
                    }
                )

                // 3) 説明文・都道府県タグを補って非公開の旅程として自動保存する
                self.quickCreateMessage = "旅程の説明とタグを作成しています…"
                self.quickCreateProgress = 0.96
                let meta = await self.makeQuickTripMeta(
                    days: days,
                    startAt: startAt,
                    routes: rc.routes,
                    country: rc.country
                )
                self.quickCreateMessage = "旅程を保存しています…"
                self.quickCreateProgress = 0.98
                let input: [String: Any?] = [
                    "username": user,
                    "tripPlanID": planId,
                    "tripPlanName": self.makeQuickTripPlanName(days: days, month0: month0),
                    "tripPlanTags": meta.tags,
                    "accessLevel": "private",
                    "publicSettings": [
                        "endSpotID": "",
                        "startSpotName": "",
                        "endSpotName": "",
                        "isHideTime": false,
                        "startSpotID": "",
                    ] as [String: Any?],
                    "identityID": me?.identityID,
                    "quoteOriginTripPlanKey": [String: Any?](),
                    "quoteDestinationTripPlanKeys": [String](),
                    "likedUsernames": [String](),
                    "startAt": startAt,
                    "displayName": me?.displayName,
                    "hasProfileImage": me?.hasProfileImage ?? false,
                    "routes": rc.routes,
                    "description": meta.description,
                    "tripVideos": "",
                    "tripExpenses": 0,
                    "tripExpensesUnit": "円",
                    "editingUser": nonBlank(me?.displayName) ?? user,
                    "tripPlanThumbnailID": sorted.first?.id,
                    "tripPlanPhotoList": sorted.map { p -> [String: Any?] in
                        [
                            "photoID": p.id,
                            "lastModifiedOn": p.input.lastModifiedSec,
                            // ギャラリー EXIF GPS を写真メモに埋め込む（ルート概要用）
                            "note": PhotoGeo.photoGeoNote(latitude: p.lat, longitude: p.lng),
                        ]
                    },
                ]
                guard let created = try await self.repo.createTripPlan(input: input) else {
                    throw GraphQLClientError.graphQL("旅程の作成に失敗しました")
                }
                self.persistDetailCache(plan: created)
                self.quickCreateProgress = 1
                self.quickCreateMessage = nil
                self.quickCreatedPlanId = created.tripPlanID ?? planId
                await self.loadProfile()
                await self.loadPlans()
            } catch {
                self.quickCreateError = error.localizedDescription
                self.quickCreateMessage = nil
            }
        }
    }

    /// 写真（撮影日時・GPS）からルート群を生成する（Web版 makeRoutesFromPhoto）。
    private func makeQuickRoutesFromPhoto(
        planId: String,
        photos: [QuickPhoto],
        generateNote: Bool,
        onAiProgress: @MainActor (Int, Int) -> Void,
        onVerifyProgress: @MainActor (Int, Int) -> Void,
        onProgress: @MainActor (Int, Int) -> Void
    ) async -> QuickRoutes {
        // 撮影日ごとにまとめ、GPS が 1km 以内の写真を同じ地点とする
        let proutes = clusterPhotosByDay(photos)
        let spotCount = proutes.reduce(0) { $0 + $1.count }

        // 各地点（同日・近距離の写真クラスタ）を AI で解析
        let aiPlaces = await recognizePlaces(nodes: proutes.flatMap { $0 }, onProgress: onAiProgress)

        // AI 推定地点をネット検索で照合
        let places = await verifyPlaces(places: aiPlaces, onProgress: onVerifyProgress)

        var routes: [[String: Any?]] = []
        var country: String?
        var lastSpot: [String: Any?] = [
            "departureTime": "",
            "note": "",
            "spotId": "",
            "arrivalTime": "",
            "name": "自宅",
            "spotType": "home",
            "transportation": "walk",
        ]
        var st = 0
        for (i, prt) in proutes.enumerated() {
            var rt: [String: Any?]
            if !prt.isEmpty {
                let rtc = await quickCreateRoute(
                    planId: planId,
                    lastAccommodation: lastSpot,
                    prt: prt,
                    spotCount: spotCount,
                    st: st,
                    aiPlaces: places,
                    generateNote: generateNote,
                    onProgress: onProgress
                )
                rt = rtc.route
                if country == nil, let c = rtc.country { country = c }
                st += prt.count
            } else {
                rt = quickEmptyRoute(dayFirst: i == 0, dayFinal: i == proutes.count - 1)
            }
            var spots = (rt["spots"] as? [[String: Any?]]) ?? []
            if var ls = spots.last {
                let lsType = (ls["spotType"] as? String) ?? ""
                if lsType != "home" && lsType != "hotel" {
                    let isLastDay = i == proutes.count - 1
                    let newLs: [String: Any?] = [
                        "departureTime": "",
                        "note": "",
                        "spotId": repo.newId(),
                        "arrivalTime": "",
                        "name": isLastDay ? "自宅" : "ホテル",
                        "spotType": isLastDay ? "home" : "hotel",
                        "transportation": "",
                    ]
                    spots.append(newLs)
                    ls = newLs
                }
                rt["spots"] = spots
                routes.append(rt)
                lastSpot = ls
            } else {
                routes.append(rt)
            }
        }
        return QuickRoutes(routes: routes, country: country)
    }

    /// 撮影日ごとにグループ化し、GPS が 1km 以内の写真を同じ地点としてまとめる。
    /// 戻り値は「日 → 地点 → 写真」の入れ子リスト（写真が無い日は空リスト）。
    private func clusterPhotosByDay(_ photos: [QuickPhoto]) -> [[[QuickPhoto]]] {
        var proutes: [[[QuickPhoto]]] = [[]]
        var curdate: Date?
        var lastLat: Double?
        var lastLng: Double?
        for photo in photos {
            let dt = dateOnly(photo.effectiveDate)
            if let cd = curdate {
                var cursor = cd
                while cursor < dt {
                    cursor = Date(timeIntervalSince1970: cursor.timeIntervalSince1970 + 86_400)
                    proutes.append([])
                    lastLat = nil
                    lastLng = nil
                }
                curdate = cursor
            } else {
                curdate = dt
            }
            let lat = photo.lat
            let lng = photo.lng
            let last = proutes.count - 1
            if let lat, let lng {
                // 1km 以内の写真は同じ地点とみなす
                if let lastLat, let lastLng, distanceKm(lat, lng, lastLat, lastLng) < 1.0 {
                    proutes[last][proutes[last].count - 1].append(photo)
                } else {
                    proutes[last].append([photo])
                }
                lastLat = lat
                lastLng = lng
            } else {
                if proutes[last].isEmpty {
                    proutes[last].append([photo])
                } else {
                    proutes[last][proutes[last].count - 1].append(photo)
                }
            }
        }
        return proutes
    }

    /// 各地点（同日・近距離でまとめた写真の集合）を AI（視覚モデル）で解析し、
    /// 代表写真ID → 推定地点 の対応を返す。
    /// API キー未設定時や枚数超過時は解析せず空を返す。
    /// - Note: Android の並列（Semaphore）は順次 await に置き換えている。
    private func recognizePlaces(
        nodes: [[QuickPhoto]],
        onProgress: @MainActor (Int, Int) -> Void
    ) async -> [String: RecognizedPlace] {
        let targets = Array(nodes.filter { !$0.isEmpty }.prefix(AppState.maxAiPhotos))
        if !PhotoAiRecognizer.isConfigured || targets.isEmpty {
            onProgress(1, 1)
            return [:]
        }
        var results: [String: RecognizedPlace] = [:]
        var done = 0
        for node in targets {
            // 地点の写真を複数枚まとめて送る（1枚目は代表写真）
            let files = node.prefix(AppState.aiPhotosPerNode).map { $0.input.file }
            let lat = node.first?.lat
            let lng = node.first?.lng
            let place = await PhotoAiRecognizer.recognize(files: files, latitude: lat, longitude: lng)
            if let place, let id = node.first?.id { results[id] = place }
            done += 1
            onProgress(done, targets.count)
        }
        return results
    }

    /// AI が推定した地点をネット検索で照合し、名称・住所をより正確な値に置き換えたマップを返す。
    /// 照合できた地点だけを上書きする。
    /// - Note: Android の並列（Semaphore）は順次 await に置き換えている。
    private func verifyPlaces(
        places: [String: RecognizedPlace],
        onProgress: @MainActor (Int, Int) -> Void
    ) async -> [String: RecognizedPlace] {
        if places.isEmpty {
            onProgress(1, 1)
            return places
        }
        let entries = Array(places).prefix(AppState.maxAiPhotos)
        var merged = places
        var done = 0
        for entry in entries {
            let verified = await PlaceVerifier.verify(place: entry.value)
            if let verified, let original = places[entry.key] {
                merged[entry.key] = RecognizedPlace(
                    name: verified.name ?? original.name,
                    address: verified.address ?? original.address,
                    country: original.country ?? verified.country,
                    spotType: original.spotType,
                    latitude: original.latitude,
                    longitude: original.longitude,
                    note: original.note,
                    confidence: original.confidence,
                    nearestStation: verified.nearestStation ?? original.nearestStation,
                    businessHourOpen: verified.businessHourOpen ?? original.businessHourOpen,
                    businessHourClose: verified.businessHourClose ?? original.businessHourClose
                )
            }
            done += 1
            onProgress(done, entries.count)
        }
        return merged
    }

    /// 1日分のルートを写真クラスタから生成する（Web版 createRoute）。
    private func quickCreateRoute(
        planId: String,
        lastAccommodation: [String: Any?],
        prt: [[QuickPhoto]],
        spotCount: Int,
        st: Int,
        aiPlaces: [String: RecognizedPlace],
        generateNote: Bool,
        onProgress: @MainActor (Int, Int) -> Void
    ) async -> QuickRouteResult {
        var lastSpot = lastAccommodation
        lastSpot["spotId"] = repo.newId()
        lastSpot["arrivalTime"] = ""
        lastSpot["departureTime"] = ""
        var spots: [[String: Any?]] = [lastSpot]
        var country: String?
        for i in prt.indices {
            onProgress(st + i, spotCount)
            let psp = prt[i]
            guard let firstPhoto = psp.first, let lastPhoto = psp.last else { continue }
            var spt: [String: Any?] = [
                "departureTime": getTimeStr(lastPhoto.effectiveDate),
                "note": "",
                "spotId": repo.newId(),
                "arrivalTime": getTimeStr(firstPhoto.effectiveDate),
                "name": "",
                "spotType": "",
                "transportation": "",
                "thumbnailID": firstPhoto.id,
                "photoIDs": getPhotoIds(psp),
            ]
            let ai = aiPlaces[firstPhoto.id]
            if let locinf = await findLocation(planId: planId, pspot: psp) {
                var laddr = locinf.address
                var lurl = locinf.url
                if let name = locinf.name, !isBlank(name) {
                    spt["name"] = String(name.prefix(AppState.maxSpotNameLength))
                }
                if let type = locinf.type, !isBlank(type) {
                    spt["spotType"] = type
                    let lat = locinf.location?.latitude
                    let lng = locinf.location?.longitude
                    if type == "hotel", let lat, let lng {
                        let hotels = await RakutenHotels.search(lat: lat, lng: lng, radius: "0.3")
                        if let hotel = hotels.hotels.first, !isBlank(hotel.name) {
                            spt["name"] = String(hotel.name.prefix(AppState.maxSpotNameLength))
                            laddr = hotel.address ?? laddr
                            lurl = hotel.link
                            if let ns = hotel.nearestStation, !isBlank(ns) {
                                spt["nearestStation"] = ns
                            }
                        }
                    }
                }
                if let laddr, !isBlank(laddr) {
                    if let lurl, !isBlank(lurl) {
                        spt["address"] = "\(laddr)(\(lurl))"
                    } else {
                        spt["address"] = laddr
                    }
                }
                if let ho = locinf.hourOpen, !isBlank(ho) { spt["businessHourOpen"] = ho }
                if let hc = locinf.hourClose, !isBlank(hc) { spt["businessHourClose"] = hc }
                if country == nil, let c = locinf.country, !isBlank(c) { country = c }
            }
            // AI が写真内容から推定した場所で不足分を補完する
            if let ai {
                if isBlank(spt["name"] as? String), let n = ai.name, !isBlank(n) {
                    spt["name"] = String(n.prefix(AppState.maxSpotNameLength))
                }
                if isBlank(spt["spotType"] as? String), !isBlank(ai.spotType) {
                    spt["spotType"] = ai.spotType
                }
                if spt["address"] == nil, let a = ai.address, !isBlank(a) { spt["address"] = a }
                if spt["nearestStation"] == nil, let ns = ai.nearestStation, !isBlank(ns) {
                    spt["nearestStation"] = ns
                }
                if spt["businessHourOpen"] == nil, let x = ai.businessHourOpen, !isBlank(x) {
                    spt["businessHourOpen"] = x
                }
                if spt["businessHourClose"] == nil, let x = ai.businessHourClose, !isBlank(x) {
                    spt["businessHourClose"] = x
                }
                // 地点の写真から生成した旅行小記を注釈として設定する
                if generateNote, let note = ai.note, !isBlank(note) { spt["note"] = note }
                if country == nil, let c = ai.country, !isBlank(c) { country = c }
            }
            // 宿泊タイプで駅が未設定なら、近隣ホテル検索から最寄り駅を補完する
            if spt["nearestStation"] == nil,
               (spt["spotType"] as? String) == "hotel" || ai?.spotType == "hotel" {
                let lat = psp.first?.lat ?? ai?.latitude
                let lng = psp.first?.lng ?? ai?.longitude
                if let lat, let lng {
                    let hotels = await RakutenHotels.search(lat: lat, lng: lng, radius: "0.5")
                    if let hotel = hotels.hotels.first {
                        if let ns = hotel.nearestStation, !isBlank(ns) { spt["nearestStation"] = ns }
                        if spt["address"] == nil, let a = hotel.address, !isBlank(a) { spt["address"] = a }
                    }
                }
            }
            if isBlank(spt["name"] as? String) {
                spt["name"] = "思い出の場所"
            }
            let lastName = lastSpot["name"] as? String
            if let lastName, !isBlank(lastName), (spt["name"] as? String) == lastName {
                // 直前の宿泊地と同じ場所なら写真を統合する
                lastSpot["departureTime"] = spt["departureTime"]
                let prev = (lastSpot["photoIDs"] as? [String]) ?? []
                let added = (spt["photoIDs"] as? [String]) ?? []
                var seen = Set<String>()
                let distinct = (prev + added).filter { seen.insert($0).inserted }
                lastSpot["photoIDs"] = Array(distinct.prefix(AppState.maxSpotPhotoNum))
            } else {
                spots.append(spt)
                if spots.count >= AppState.maxSpotNum { break }
            }
        }
        return QuickRouteResult(
            route: ["routeID": repo.newId(), "spots": spots],
            country: country
        )
    }

    /// 写真クラスタから searchGeoCodes で場所情報を取得する（Web版 findLocation）。
    private func findLocation(planId: String, pspot: [QuickPhoto]) async -> GeoCodeResult? {
        var geocodes: [[String: Any?]] = []
        for photo in pspot {
            if let lat = photo.lat, let lng = photo.lng {
                geocodes.append(["photoID": photo.id, "latitude": lat, "longitude": lng])
            }
        }
        if geocodes.isEmpty { return nil }
        var weekday: Int?
        if let dt = pspot.first?.dateTime { weekday = dayOfWeekSun0(dt) }
        return try? await repo.searchGeoCodes(
            tripPlanID: planId,
            geocodes: geocodes,
            language: "ja",
            weekday: weekday
        )
    }

    /// 写真がない日のテンプレートルート（Web版 createEmptyRoute）。
    private func quickEmptyRoute(dayFirst: Bool, dayFinal: Bool) -> [String: Any?] {
        emptyRoute(dayFirst: dayFirst, dayFinal: dayFinal)
    }

    // MARK: - 日付・距離ユーティリティ

    /// 時刻を 0 時に切り捨てた日付を返す（Android `dateOnly`）。
    private func dateOnly(_ dt: Date) -> Date {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: dt)
        return Calendar.current.date(from: comps) ?? dt
    }

    /// "yyyy-MM-dd" 文字列（Android SimpleDateFormat("yyyy-MM-dd", Locale.US)）。
    private func toDateString(_ dt: Date) -> String {
        QuickDateFormatters.isoDate.string(from: dt)
    }

    /// "HH:mm" 文字列（Android `getTimeStr`）。
    private func getTimeStr(_ dt: Date) -> String {
        QuickDateFormatters.time.string(from: dt)
    }

    /// JS の Date.getDay() と同じ（日曜=0〜土曜=6）。
    private func dayOfWeekSun0(_ dt: Date) -> Int {
        Calendar.current.component(.weekday, from: dt) - 1
    }

    /// 2 地点間の距離（km）。Android `distanceKm` と同一の球面公式。
    private func distanceKm(_ lat1: Double, _ lng1: Double, _ lat2: Double, _ lng2: Double) -> Double {
        let r = Double.pi / 180.0
        let la1 = lat1 * r
        let lo1 = lng1 * r
        let la2 = lat2 * r
        let lo2 = lng2 * r
        return 6371.0 * acos(
            cos(la1) * cos(la2) * cos(lo2 - lo1) + sin(la1) * sin(la2)
        )
    }

    /// 旅程名に季節を付与する（Web版 create-button.tsx の makeTripPlanName）。
    private func makeQuickTripPlanName(days: Int, month0: Int) -> String {
        let season: String
        switch month0 {
        case 11, 0, 1: season = "冬"
        case 2, 3, 4: season = "春"
        case 5, 6, 7: season = "夏"
        default: season = "秋"
        }
        return "\(season)の\(daysTag(days))の旅"
    }

    private func makeQuickTags(days: Int, country: String?) -> [String] {
        var tags = [daysTag(days)]
        if let country, !isBlank(country) {
            for tag in country.split(separator: "|").map(String.init) {
                if !isBlank(tag) && !tags.contains(tag) { tags.append(tag) }
            }
        }
        return tags
    }

    /// 写真生成旅程の説明文（目的・日程・特徴）とタグ（日程・国・都道府県）を作る。
    private func makeQuickTripMeta(
        days: Int,
        startAt: String,
        routes: [[String: Any?]],
        country: String?
    ) async -> QuickTripMeta {
        var spotLines: [String] = []
        var textForPref: [String] = []
        for (dayIndex, route) in routes.enumerated() {
            let spots = (route["spots"] as? [[String: Any?]]) ?? []
            for spot in spots {
                let name = ((spot["name"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let address = ((spot["address"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let note = ((spot["note"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let spotType = (spot["spotType"] as? String) ?? ""
                if spotType == "home" || name.isEmpty { continue }
                var line = "\(dayIndex + 1)日目: \(name)"
                if !address.isEmpty { line += "（\(address)）" }
                if !note.isEmpty { line += " / \(note)" }
                spotLines.append(line)
                textForPref.append(name)
                textForPref.append(address)
            }
        }
        let prefectures = JapanRegions.extractPrefectures(textForPref.joined(separator: "\n"))
        var seen = Set<String>()
        let tags = (makeQuickTags(days: days, country: country) + prefectures)
            .filter { seen.insert($0).inserted }
        let daysLabel = daysTag(days)
        let aiDesc = await PhotoAiRecognizer.summarizeTrip(
            daysLabel: daysLabel,
            startAt: startAt,
            spotLines: spotLines,
            prefectures: prefectures
        )
        let description: String
        if let aiDesc, !isBlank(aiDesc) {
            description = aiDesc
        } else {
            description = buildFallbackQuickDescription(
                daysLabel: daysLabel,
                startAt: startAt,
                spotLines: spotLines,
                prefectures: prefectures
            )
        }
        return QuickTripMeta(description: description, tags: tags)
    }

    private func buildFallbackQuickDescription(
        daysLabel: String,
        startAt: String,
        spotLines: [String],
        prefectures: [String]
    ) -> String {
        var places: [String] = []
        var seen = Set<String>()
        for line in spotLines {
            let after = substringAfter(line, ": ")
            let name = substringBefore(after, "（").trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty && seen.insert(name).inserted { places.append(name) }
            if places.count >= 6 { break }
        }
        let placePart = places.isEmpty ? "写真の撮影地" : places.joined(separator: "、")
        let prefPart = prefectures.isEmpty ? "" : "主なエリアは\(prefectures.joined(separator: "、"))。"
        return "\(daysLabel)の旅（出発日 \(startAt)）。" +
            "写真から自動作成した旅程で、\(placePart) などを巡ります。" +
            prefPart +
            "各地の様子は写真と小記に残しています。"
    }

    private func getPhotoIds(_ psp: [QuickPhoto]) -> [String] {
        psp.prefix(AppState.maxSpotPhotoNum).map { $0.id }
    }

    // MARK: - 日程テンプレート（他ファイルからも参照）

    /// 「2泊3日」「日帰り」のような日程ラベル（Android `daysTag`）。
    func daysTag(_ days: Int) -> String {
        days > 0 ? "\(days)泊\(days + 1)日" : "日帰り"
    }

    /// "YYYY-MM-DD" 形式かつ実在する日付かどうか（schema の AWSDate! は空文字を受け付けない）。
    func isValidDate(_ value: String) -> Bool {
        let v = value.trimmingCharacters(in: .whitespacesAndNewlines)
        guard v.range(of: #"^\d{4}-\d{2}-\d{2}$"#, options: .regularExpression) != nil else {
            return false
        }
        return QuickDateFormatters.isoDate.date(from: v) != nil
    }

    /// Web版 create-button.tsx の makeRoutes/createEmptyRoute と同じテンプレート。
    func buildRoutes(days: Int) -> [[String: Any?]] {
        var routes: [[String: Any?]] = [emptyRoute(dayFirst: true, dayFinal: days == 0)]
        for i in 0..<days {
            routes.append(emptyRoute(dayFirst: false, dayFinal: days - 1 == i))
        }
        return routes
    }

    /// 写真がない日のテンプレートルート（1 日分）。Web版 createEmptyRoute と同じ。
    func emptyRoute(dayFirst: Bool, dayFinal: Bool) -> [String: Any?] {
        let spots: [[String: Any?]] = [
            [
                "departureTime": "09:00",
                "note": "",
                "spotId": repo.newId(),
                "arrivalTime": "",
                "name": dayFirst ? "自宅" : "ホテル",
                "spotType": dayFirst ? "home" : "hotel",
                "transportation": "walk",
            ],
            [
                "departureTime": "17:30",
                "note": "",
                "spotId": repo.newId(),
                "arrivalTime": "09:30",
                "name": "観光スポット",
                "spotType": "",
                "transportation": "",
            ],
            [
                "departureTime": "",
                "note": "",
                "spotId": repo.newId(),
                "arrivalTime": "19:00",
                "name": dayFinal ? "自宅" : "ホテル",
                "spotType": dayFinal ? "home" : "hotel",
                "transportation": "",
            ],
        ]
        return ["routeID": repo.newId(), "spots": spots]
    }
}
