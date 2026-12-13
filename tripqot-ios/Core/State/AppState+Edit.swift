import Foundation

// 旅程の編集・写真・公開を扱う AppState 拡張。
// Android 版 `ui/AppViewModel.kt` の該当メソッド群を忠実に移植したもの。
extension AppState {

    // MARK: - 旅程編集

    /// 自分の旅程を編集用に読み込み、編集ロックを取得する。
    func openPlanEdit(owner: String, planId: String) {
        editPlan = nil
        editError = nil
        editMessage = nil
        editBusy = true
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                guard let plan = try await self.repo.getTripPlan(username: owner, tripPlanID: planId) else {
                    throw GraphQLClientError.graphQL("旅程の読み込みに失敗しました")
                }
                self.editPlan = plan
                self.acquireEditLock(plan, quiet: true)
            } catch {
                self.editError = errorText(error, fallback: "旅程の読み込みに失敗しました")
            }
        }
    }

    /// 編集モード終了(ロック解放)。
    func finishEdit() {
        if let plan = editPlan {
            Task { @MainActor in
                do {
                    guard let owner = plan.username else { return }
                    guard let planId = plan.tripPlanID else { return }
                    _ = try await self.repo.updateUserTripPlan(
                        username: owner,
                        tripPlanID: planId,
                        accessCode: plan.accessCode,
                        type: AppState.uptypeEnd
                    )
                } catch {
                    // 無視
                }
            }
        }
        editPlan = nil
        editError = nil
        editMessage = nil
    }

    /// 編集ロックの取得(編集開始を通知)。quiet 時はエラーを表示しない。
    private func acquireEditLock(_ plan: TripPlan, quiet: Bool) {
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        if owner != username { return }
        Task { @MainActor in
            do {
                let updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: plan.accessCode,
                    type: AppState.uptypeStart
                )
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
            } catch {
                if !quiet {
                    self.editError = errorText(error, fallback: "編集の開始に失敗しました")
                }
            }
        }
    }

    /// 旅程の属性(名前・タグ・説明・費用・通貨単位など)の更新。
    /// Web版 edit-plan-attributes.tsx と同じく標準の updateTripPlan を使う。
    func updatePlanAttributes(attributes: [String: Any?]) {
        guard let plan = editPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                var input: [String: Any?] = ["username": owner, "tripPlanID": planId]
                for (key, value) in attributes { input[key] = value }
                let updated = try await self.repo.updateTripPlan(input: input)
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
                self.editMessage = "保存しました"
            } catch {
                self.editError = errorText(error, fallback: "更新に失敗しました")
            }
        }
    }

    /// 出発日の更新(Web版 trip-plan-date.tsx と同じ attrUpd)。
    func updatePlanStartAt(startAt: String) {
        guard let plan = editPlan else { return }
        applyEdit(plan, type: AppState.uptypeAttrUpd, attributes: ["startAt": startAt])
    }

    /// 編集画面の「保存」ボタン。基本情報(名前/タグ/説明/費用)と出発日を保存し、
    /// 編集ロックを解放してから旅程詳細(プレビュー)へ遷移する。
    /// 日程・地点・写真は各操作時に保存済みのため、ここでは全体の確定と遷移のみ行う。
    func saveEditAndPreview(attributes: [String: Any?], startAt: String) {
        guard let plan = editPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                // 基本情報を保存(Web版 edit-plan-attributes.tsx と同じ標準 updateTripPlan)
                var input: [String: Any?] = ["username": owner, "tripPlanID": planId]
                for (key, value) in attributes { input[key] = value }
                _ = try await self.repo.updateTripPlan(input: input)
                // 出発日を保存(Web版 trip-plan-date.tsx と同じ attrUpd)
                if !startAt.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    _ = try await self.repo.updateUserTripPlan(
                        username: owner,
                        tripPlanID: planId,
                        accessCode: plan.accessCode,
                        type: AppState.uptypeAttrUpd,
                        attributes: ["startAt": startAt]
                    )
                }
                // 編集ロックを解放
                _ = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: plan.accessCode,
                    type: AppState.uptypeEnd
                )
                // 編集画面を旅程詳細(プレビュー)に置き換える
                self.editPlan = nil
                self.editError = nil
                self.editMessage = nil
                self.replaceTop(.tripDetail(username: owner, tripPlanID: planId, accessCode: plan.accessCode))
            } catch {
                self.editError = errorText(error, fallback: "保存に失敗しました")
            }
        }
    }

    func addRoute(routeIndex: Int) {
        guard let plan = editPlan else { return }
        let n = plan.routes?.count ?? 0
        if n > AppState.maxDayNum {
            editMessage = "日程は最大\(AppState.maxDayNum + 1)日まで追加できます"
            return
        }
        // Lambda は routeIndex の直後へ挿入。有効範囲は -1 .. n-1（n は越界でデータ不正）。
        let insertAfter = min(max(routeIndex, -1), max(n - 1, -1))
        applyEdit(
            plan,
            type: AppState.uptypeRouteAdd,
            route: ["routeIndex": insertAfter, "routeID": repo.newId()]
        )
    }

    func deleteRoute(routeIndex: Int) {
        guard let plan = editPlan else { return }
        guard let route = getOrNull(plan.routes, routeIndex) else { return }
        applyEdit(
            plan,
            type: AppState.uptypeRouteDel,
            route: ["routeIndex": routeIndex, "routeID": route.routeID]
        )
    }

    func addSpot(routeIndex: Int, spotIndex: Int) {
        guard let plan = editPlan else { return }
        guard let route = getOrNull(plan.routes, routeIndex) else { return }
        if (route.spots?.count ?? 0) >= AppState.maxSpotNum {
            editMessage = "1日の地点は最大\(AppState.maxSpotNum)件までです"
            return
        }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        let spotId = repo.newId()
        let defaultName = nextTemporarySpotName(plan)
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                // 1) 地点を追加(spotIndex の直後。先頭追加は -1)
                var updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: plan.accessCode,
                    type: AppState.uptypeSpotAdd,
                    route: ["routeIndex": routeIndex, "routeID": route.routeID],
                    spot: ["spotIndex": spotIndex, "spotId": spotId, "name": defaultName]
                )
                // 2) バックエンドが ADD 時に name を無視する場合があるため、空なら UPD で仮地点名を入れる
                if let u = updated {
                    let newSpots = getOrNull(u.routes, routeIndex)?.spots
                    let newIndex = newSpots?.firstIndex(where: { $0.spotId == spotId }) ?? -1
                    let newSpot = getOrNull(newSpots, newIndex)
                    let newNameBlank = newSpot?.name?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true
                    if newIndex >= 0 && newNameBlank {
                        let again = try await self.repo.updateUserTripPlan(
                            username: owner,
                            tripPlanID: planId,
                            accessCode: u.accessCode ?? plan.accessCode,
                            type: AppState.uptypeSpotUpd,
                            route: ["routeIndex": routeIndex, "routeID": route.routeID],
                            spot: ["spotIndex": newIndex, "spotId": spotId, "name": defaultName]
                        )
                        updated = again ?? u
                    }
                    if let final = updated {
                        self.applyUpdatedPlan(plan: final)
                    }
                }
            } catch {
                self.editError = errorText(error, fallback: "更新に失敗しました")
            }
        }
    }

    /// 旅程全体で未使用の「仮地点N」名を返す。
    private func nextTemporarySpotName(_ plan: TripPlan) -> String {
        var used = Set<Int>()
        for route in plan.routes ?? [] {
            for spot in route.spots ?? [] {
                let name = (spot.name ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let range = NSRange(name.startIndex..<name.endIndex, in: name)
                if let match = AppState.temporarySpotNameRegex.firstMatch(in: name, options: [], range: range),
                   match.numberOfRanges == 2,
                   let numRange = Range(match.range(at: 1), in: name),
                   let num = Int(name[numRange]) {
                    used.insert(num)
                }
            }
        }
        var n = 1
        while used.contains(n) { n += 1 }
        return "仮地点\(n)"
    }

    func saveSpot(routeIndex: Int, spotIndex: Int, values: [String: Any?]) {
        guard let plan = editPlan else { return }
        guard let route = getOrNull(plan.routes, routeIndex) else { return }
        var spot: [String: Any?] = ["spotIndex": spotIndex]
        for (key, value) in values { spot[key] = value }
        applyEdit(
            plan,
            type: AppState.uptypeSpotUpd,
            route: ["routeIndex": routeIndex, "routeID": route.routeID],
            spot: spot
        )
    }

    func deleteSpot(routeIndex: Int, spotIndex: Int) {
        guard let plan = editPlan else { return }
        guard let route = getOrNull(plan.routes, routeIndex) else { return }
        guard let spot = getOrNull(route.spots, spotIndex) else { return }
        applyEdit(
            plan,
            type: AppState.uptypeSpotDel,
            route: ["routeIndex": routeIndex, "routeID": route.routeID],
            spot: ["spotIndex": spotIndex, "spotId": spot.spotId]
        )
    }

    /// 旅程の編集操作(日程・地点・属性)を実行し、結果を編集画面へ反映する。
    private func applyEdit(
        _ plan: TripPlan,
        type: Int,
        attributes: [String: Any?]? = nil,
        route: [String: Any?]? = nil,
        spot: [String: Any?]? = nil
    ) {
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                let updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: plan.accessCode,
                    type: type,
                    attributes: attributes,
                    route: route,
                    spot: spot
                )
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
            } catch {
                self.editError = errorText(error, fallback: "更新に失敗しました")
            }
        }
    }

    // MARK: - 写真

    /// 旅程の写真をアップロードする。Web版 post-trip-plan-photo.tsx と同じく
    /// S3(protected)へ `${tripPlanID}/${photoID}` で保存し、tripPlanPhotoList を
    /// 最終変更日時の昇順で更新する(attrUpd)。
    func uploadTripPlanPhotos(files: [URL]) {
        if files.isEmpty { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                _ = try await self.uploadTripPlanPhotosSuspend(files: files)
                self.editMessage = "写真を追加しました"
            } catch {
                self.editError = errorText(error, fallback: "写真の追加に失敗しました")
            }
        }
    }

    /// 旅程へ写真をアップロードし、追加された photoID 一覧を返す。
    /// 地点編集ダイアログからアルバム直接追加する際に使う。
    /// `gpsList` は各ファイルに対応する EXIF GPS(圧縮前に取得したもの)。note に保存し AI 認識で使う。
    func uploadTripPlanPhotosSuspend(
        files: [URL],
        gpsList: [(Double, Double)?] = []
    ) async throws -> [String] {
        if files.isEmpty { return [] }
        guard let plan = editPlan else {
            throw GraphQLClientError.graphQL("旅程が読み込まれていません")
        }
        guard let owner = plan.username else {
            throw GraphQLClientError.graphQL("旅程の所有者が不明です")
        }
        guard let planId = plan.tripPlanID else {
            throw GraphQLClientError.graphQL("旅程IDが不明です")
        }
        var added: [TripPlanPhoto] = []
        for (index, file) in files.enumerated() {
            let photoId = repo.newId()
            _ = try await repo.uploadImage(key: "\(planId)/\(photoId)", localFile: file)
            let gps = getOrNull(gpsList, index) ?? nil
            var photo = TripPlanPhoto()
            photo.photoID = photoId
            photo.note = PhotoGeo.photoGeoNote(latitude: gps?.0, longitude: gps?.1) ?? ""
            let modified = (try? FileManager.default.attributesOfItem(atPath: file.path))?[.modificationDate] as? Date
            photo.lastModifiedOn = modified.map { Int($0.timeIntervalSince1970) }
            added.append(photo)
        }
        let existing = plan.tripPlanPhotoList ?? []
        let merged = (added + existing).sorted { ($0.lastModifiedOn ?? 0) < ($1.lastModifiedOn ?? 0) }
        let updated = try await repo.updateUserTripPlan(
            username: owner,
            tripPlanID: planId,
            accessCode: plan.accessCode,
            type: AppState.uptypeAttrUpd,
            attributes: ["tripPlanPhotoList": merged.map { photoToMap($0) }]
        )
        if let updated {
            applyUpdatedPlan(plan: updated)
        }
        return added.compactMap { $0.photoID }
    }

    /// 旅程のサムネイルに設定(Web版 trip-plan-photo-edit-button.tsx と同じ標準 updateTripPlan)。
    func setTripPlanThumbnail(photoID: String) {
        guard let plan = editPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                let updated = try await self.repo.updateTripPlan(input: [
                    "username": owner,
                    "tripPlanID": planId,
                    "tripPlanThumbnailID": photoID,
                ])
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
                self.editMessage = "サムネイルを設定しました"
            } catch {
                self.editError = errorText(error, fallback: "サムネイルの設定に失敗しました")
            }
        }
    }

    /// 旅程の写真のメモ(note)を保存する(Web版 post-trip-plan-photo.tsx の note 相当)。
    func setTripPlanPhotoNote(photoID: String, note: String) {
        guard let plan = editPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                guard let photoList = plan.tripPlanPhotoList else { return }
                let updatedList = photoList.map { p -> TripPlanPhoto in
                    if p.photoID == photoID {
                        // 既存のギャラリー GPS マーカーは消さない
                        var copy = p
                        copy.note = PhotoGeo.mergePhotoNoteWithGeo(userNote: note, existingNote: p.note)
                        return copy
                    }
                    return p
                }
                let updated = try await self.repo.updateUserTripPlan(
                    username: owner,
                    tripPlanID: planId,
                    accessCode: plan.accessCode,
                    type: AppState.uptypeAttrUpd,
                    attributes: ["tripPlanPhotoList": updatedList.map { self.photoToMap($0) }]
                )
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
                self.editMessage = "写真のメモを保存しました"
            } catch {
                self.editError = errorText(error, fallback: "写真のメモの保存に失敗しました")
            }
        }
    }

    /// 旅程の写真を削除する。Web版 delete-trip-plan-photo.tsx と同じく
    /// S3 から削除し、地点との紐づけ解除・サムネイル再設定・ルート更新をまとめて行う。
    func deleteTripPlanPhotos(photoIDs: [String]) {
        if photoIDs.isEmpty { return }
        guard let plan = editPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                let selected = Set(photoIDs)
                let deletedThumbnail = plan.tripPlanThumbnailID.map { selected.contains($0) } ?? false

                var newRoutes: [RouteModel]? = nil
                if let routes = plan.routes {
                    newRoutes = routes.map { r in
                        var newR = r
                        newR.spots = r.spots?.map { s in
                            let remaining = s.photoIDs?.filter { !selected.contains($0) }
                            let thumb: String?
                            if let tid = s.thumbnailID, selected.contains(tid) {
                                thumb = remaining?.first ?? ""
                            } else {
                                thumb = s.thumbnailID
                            }
                            var newS = s
                            newS.photoIDs = remaining
                            newS.thumbnailID = thumb
                            return newS
                        }
                        return newR
                    }
                }

                let remainingList = plan.tripPlanPhotoList?.filter { !selected.contains($0.photoID ?? "") } ?? []
                let thumbnailId: String
                if !deletedThumbnail {
                    thumbnailId = plan.tripPlanThumbnailID ?? ""
                } else {
                    thumbnailId = remainingList.first?.photoID ?? ""
                }

                for id in photoIDs {
                    _ = try? await self.repo.removeImage(key: "\(planId)/\(id)")
                }

                var input: [String: Any?] = [
                    "username": owner,
                    "tripPlanID": planId,
                    "tripPlanPhotoList": remainingList.map { self.photoToMap($0) },
                    "tripPlanThumbnailID": thumbnailId,
                ]
                if let newRoutes {
                    input["routes"] = newRoutes.map { self.routeToMap($0) }
                }

                let updated = try await self.repo.updateTripPlan(input: input)
                if let updated {
                    self.applyUpdatedPlan(plan: updated)
                }
                self.editMessage = "写真を削除しました"
            } catch {
                self.editError = errorText(error, fallback: "写真の削除に失敗しました")
            }
        }
    }

    /// TripPlanPhoto を GraphQL 入力用の Map へ変換する。
    func photoToMap(_ p: TripPlanPhoto) -> [String: Any?] {
        return [
            "photoID": p.photoID,
            "note": p.note,
            "lastModifiedOn": p.lastModifiedOn,
        ]
    }

    /// RouteModel を GraphQL 入力用の Map へ変換する。
    func routeToMap(_ r: RouteModel) -> [String: Any?] {
        return [
            "routeID": r.routeID,
            "spots": r.spots?.map { spotToMap($0) },
        ]
    }

    /// SpotModel を GraphQL 入力用の Map へ変換する。
    func spotToMap(_ s: SpotModel) -> [String: Any?] {
        return [
            "spotId": s.spotId,
            "name": s.name,
            "departureTime": s.departureTime,
            "note": s.note,
            "spotType": s.spotType,
            "arrivalTime": s.arrivalTime,
            "transportation": s.transportation,
            "transportationNote": s.transportationNote,
            "thumbnailID": s.thumbnailID,
            "photoIDs": s.photoIDs,
            "videos": s.videos,
            "address": s.address,
            "nearestStation": s.nearestStation,
            "businessHourOpen": s.businessHourOpen,
            "businessHourClose": s.businessHourClose,
            "budget": s.budget,
            "budgetUnit": s.budgetUnit,
        ]
    }

    // MARK: - 公開設定

    /// 公開設定を保存する(private/limited/public)。公開後は詳細を再読込する。
    func publishPlan(
        accessLevel: String,
        startSpotID: String,
        startSpotName: String,
        endSpotID: String,
        endSpotName: String,
        isHideTime: Bool
    ) {
        guard let plan = editPlan ?? detailPlan else { return }
        guard let owner = plan.username else { return }
        guard let planId = plan.tripPlanID else { return }
        if accessLevel != "private"
            && (startSpotID.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                || endSpotID.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) {
            editError = "公開するには開始地点と終了地点を指定してください"
            return
        }
        editBusy = true
        editError = nil
        editMessage = nil
        Task { @MainActor in
            defer { self.editBusy = false }
            do {
                let me = self.profile
                let accessCode: String
                if accessLevel == "limited"
                    && (plan.accessCode?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true) {
                    accessCode = self.repo.newId() + self.repo.newId()
                } else {
                    accessCode = plan.accessCode ?? ""
                }
                let publicSettings: [String: Any?] = [
                    "isHideTime": isHideTime,
                    "startSpotID": startSpotID,
                    "startSpotName": startSpotName,
                    "endSpotID": endSpotID,
                    "endSpotName": endSpotName,
                ]
                let input: [String: Any?] = [
                    "username": owner,
                    "tripPlanID": planId,
                    "publicSettings": publicSettings,
                    "searchString": accessLevel == "public"
                        ? self.createSearchString(
                            plan: plan,
                            displayName: me?.displayName,
                            startSpotID: startSpotID,
                            endSpotID: endSpotID
                        )
                        : "",
                    "accessCode": accessCode,
                    "accessLevel": accessLevel,
                ]
                guard let updated = try await self.repo.updateTripPlan(input: input) else {
                    throw GraphQLClientError.graphQL("公開設定の保存に失敗しました")
                }
                if accessLevel == "public"
                    && (plan.firstPublishedOn?.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ?? true) {
                    _ = try? await self.repo.addFirstPublishedOn(username: owner, tripPlanID: planId)
                }
                self.applyUpdatedPlan(plan: updated, asEdit: self.editPlan != nil)
                self.detailPlan = updated
                self.editMessage = "公開設定を保存しました"
                await self.loadProfile()
            } catch {
                self.editError = errorText(error, fallback: "公開設定の保存に失敗しました")
            }
        }
    }

    /// Web版 useCreateSearchString と同じ検索文字列を生成。
    func createSearchString(
        plan: TripPlan,
        displayName: String?,
        startSpotID: String,
        endSpotID: String
    ) -> String {
        var sb = ""
        sb += plan.username ?? ""
        if let displayName, !displayName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            sb += "," + displayName
        }
        for tag in plan.tripPlanTags ?? [] {
            sb += ",#" + tag
        }
        var isPublic = false
        for route in plan.routes ?? [] {
            for spot in route.spots ?? [] {
                if spot.spotId == startSpotID { isPublic = true }
                if isPublic { sb += "," + (spot.name ?? "") }
                if spot.spotId == endSpotID { isPublic = false }
            }
        }
        return sb
    }

    // MARK: - 補助

    /// 範囲外は nil を返す安全な添字アクセス(Android getOrNull 相当)。
    private func getOrNull<T>(_ array: [T]?, _ index: Int) -> T? {
        guard let array, index >= 0, index < array.count else { return nil }
        return array[index]
    }

    /// 例外メッセージを取得し、空なら fallback を返す(Android `e.message ?: fallback` 相当)。
    private func errorText(_ error: Error, fallback: String) -> String {
        let message = error.localizedDescription
        return message.isEmpty ? fallback : message
    }
}
