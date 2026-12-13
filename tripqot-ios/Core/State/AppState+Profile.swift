import Foundation
import AVFoundation

// Android 版 AppViewModel.kt のタイムライン・AI・プロフィール周辺の機能メソッドを
// そのまま Swift の extension AppState へ移植したもの。

/// AI チャットの開始/追加質問で投げる業務エラー（Kotlin の IllegalStateException 相当）。
private struct ChatFlowError: LocalizedError {
    let message: String
    var errorDescription: String? { message }
}

/// 地点動画のアップロードで投げる業務エラー（Android の IllegalArgumentException 相当）。
private enum SpotVideoError: LocalizedError {
    case unsupportedFormat
    case tooLong(currentSeconds: Int64)
    case unreadable

    var errorDescription: String? {
        switch self {
        case .unsupportedFormat:
            return "対応していない動画形式です（MP4 / MOV / WebM / 3GP などをご利用ください）"
        case .tooLong(let currentSeconds):
            return "動画は\(AppState.maxSpotVideoSeconds)秒以内にしてください（現在 \(currentSeconds)秒）"
        case .unreadable:
            return "動画を読み取れませんでした"
        }
    }
}

/// 文字列が nil または空白のみかどうか（Kotlin の `isNullOrBlank()` 相当）。
private func isBlankOrNil(_ s: String?) -> Bool {
    guard let s else { return true }
    return s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
}

/// 空白でなければ元の文字列を返す（Kotlin の `takeIf { it.isNotBlank() }` 相当）。
private func nonBlank(_ s: String?) -> String? {
    isBlankOrNil(s) ? nil : s
}

/// 先頭から順に、空白でない最初の値を返す（Kotlin の `listOfNotNull(...).firstOrNull { it.isNotBlank() }` 相当）。
private func firstNonBlank(_ values: [String?]) -> String? {
    for value in values where !isBlankOrNil(value) { return value }
    return nil
}

/// ミリ秒を秒へ切り上げる（Kotlin の `(ms + 999) / 1000` 相当）。
private func secondsCeil(_ ms: Int64) -> Int64 { (ms + 999) / 1000 }

extension AppState {

    // MARK: - タイムライン

    /// S3(protected) の画像 URL を取得する（失敗時は nil）。
    func imageUrl(key: String, identityId: String? = nil) async -> String? {
        try? await repo.getImageUrl(key: key, identityId: identityId)
    }

    /// 地点に紐づけた写真から AI(視覚モデル) + GPS 逆引きで
    /// 地点名・旅行小記・住所・最寄り駅・営業時間を推定する。
    /// 写真は S3 から一時ファイルへダウンロードして解析する。生成できなければ nil を返す。
    func generateSpotPlaceFromPhotos(
        planId: String?,
        identityID: String?,
        photoIDs: [String]
    ) async -> RecognizedPlace? {
        guard let planId, !isBlankOrNil(planId), !photoIDs.isEmpty else { return nil }
        let ids = photoIDs.filter { !isBlankOrNil($0) }.prefix(AppState.aiPhotosPerNode)

        // アップロード時に note へ保存した GPS(__TQGEO__)を優先（圧縮 JPEG は EXIF GPS が落ちる）
        var gpsFromNotes: (latitude: Double, longitude: Double)?
        for id in ids {
            let photo = editPlan?.tripPlanPhotoList?.first(where: { $0.photoID == id })
            if let gps = PhotoGeo.parsePhotoGeo(photo?.note) {
                gpsFromNotes = gps
                break
            }
        }

        var files: [URL] = []
        for photoId in ids {
            do {
                let data = try await repo.downloadImage(
                    key: "\(planId)/\(photoId)",
                    identityId: identityID
                )
                let file = makeAiTempFile()
                try data.write(to: file)
                files.append(file)
            } catch {
                continue
            }
        }
        if files.isEmpty && gpsFromNotes == nil { return nil }

        var gpsFromExif: (latitude: Double, longitude: Double)?
        for file in files {
            let meta = PhotoMetadataReader.read(from: file)
            if let lat = meta.latitude, let lng = meta.longitude {
                gpsFromExif = (lat, lng)
                break
            }
        }
        let gps = gpsFromNotes ?? gpsFromExif

        // 1) Web と同じ searchGeoCodes(GPS→地点名・住所)
        var geo: GeoCodeResult?
        if let gps {
            geo = try? await repo.searchGeoCodes(
                tripPlanID: planId,
                geocodes: [[
                    "photoID": ids.first ?? "",
                    "latitude": gps.latitude,
                    "longitude": gps.longitude,
                ]],
                language: "ja",
                weekday: nil
            )
        }

        // 2) 視覚モデルで小記 + 地点補完
        var ai: RecognizedPlace?
        if PhotoAiRecognizer.isConfigured && !files.isEmpty {
            ai = await PhotoAiRecognizer.recognize(
                files: files,
                latitude: gps?.latitude,
                longitude: gps?.longitude
            )
        }
        for file in files { try? FileManager.default.removeItem(at: file) }

        // 3) ネット照合 / 逆ジオコーディング
        let seed = RecognizedPlace(
            name: nonBlank(geo?.name) ?? ai?.name,
            address: nonBlank(geo?.address) ?? ai?.address,
            country: nonBlank(geo?.country) ?? ai?.country,
            spotType: nonBlank(geo?.type) ?? (ai?.spotType ?? ""),
            latitude: gps?.latitude ?? ai?.latitude ?? geo?.location?.latitude,
            longitude: gps?.longitude ?? ai?.longitude ?? geo?.location?.longitude,
            note: ai?.note,
            confidence: ai?.confidence ?? (geo != nil ? 0.8 : 0.0),
            nearestStation: ai?.nearestStation,
            businessHourOpen: nonBlank(geo?.hourOpen) ?? ai?.businessHourOpen,
            businessHourClose: nonBlank(geo?.hourClose) ?? ai?.businessHourClose
        )
        if isBlankOrNil(seed.name) && isBlankOrNil(seed.note)
            && isBlankOrNil(seed.address) && isBlankOrNil(seed.nearestStation) {
            return nil
        }

        let verified = await PlaceVerifier.verify(place: seed)
        var merged: RecognizedPlace
        if let verified {
            merged = RecognizedPlace(
                name: firstNonBlank([verified.name, seed.name]),
                address: firstNonBlank([verified.address, seed.address]),
                country: firstNonBlank([seed.country, verified.country]),
                spotType: seed.spotType,
                latitude: seed.latitude,
                longitude: seed.longitude,
                note: seed.note,
                confidence: seed.confidence,
                nearestStation: firstNonBlank([verified.nearestStation, seed.nearestStation]),
                businessHourOpen: firstNonBlank([verified.businessHourOpen, seed.businessHourOpen]),
                businessHourClose: firstNonBlank([verified.businessHourClose, seed.businessHourClose])
            )
        } else {
            merged = seed
        }

        // 宿泊付近なら楽天から最寄り駅を補完
        if isBlankOrNil(merged.nearestStation) {
            if let lat = merged.latitude, let lng = merged.longitude {
                let hotels = await RakutenHotels.search(lat: lat, lng: lng, radius: "0.5")
                if let hotel = hotels.hotels.first {
                    let station = nonBlank(hotel.nearestStation) ?? merged.nearestStation
                    let address = nonBlank(merged.address) ?? hotel.address
                    let name: String?
                    if !isBlankOrNil(merged.name) {
                        name = merged.name
                    } else if !isBlankOrNil(hotel.name)
                        && (merged.spotType == "hotel"
                            || hotel.name.contains("ホテル")
                            || hotel.name.contains("旅館")) {
                        name = String(hotel.name.prefix(AppState.maxSpotNameLength))
                    } else {
                        name = merged.name
                    }
                    merged = RecognizedPlace(
                        name: name,
                        address: address,
                        country: merged.country,
                        spotType: merged.spotType,
                        latitude: merged.latitude,
                        longitude: merged.longitude,
                        note: merged.note,
                        confidence: merged.confidence,
                        nearestStation: station,
                        businessHourOpen: merged.businessHourOpen,
                        businessHourClose: merged.businessHourClose
                    )
                }
            }
        }

        // 名称が空で住所がある場合は住所先頭を名称にする
        if isBlankOrNil(merged.name) && !isBlankOrNil(merged.address) {
            let head = (merged.address?.components(separatedBy: ",").first ?? "")
                .trimmingCharacters(in: .whitespacesAndNewlines)
            merged = RecognizedPlace(
                name: String(head.prefix(AppState.maxSpotNameLength)),
                address: merged.address,
                country: merged.country,
                spotType: merged.spotType,
                latitude: merged.latitude,
                longitude: merged.longitude,
                note: merged.note,
                confidence: merged.confidence,
                nearestStation: merged.nearestStation,
                businessHourOpen: merged.businessHourOpen,
                businessHourClose: merged.businessHourClose
            )
        }
        return merged
    }

    /// - Note: Android 版では @deprecated。互換のため残す。新規は `generateSpotPlaceFromPhotos` を使う。
    func generateSpotNote(
        planId: String?,
        identityID: String?,
        photoIDs: [String]
    ) async -> String? {
        let place = await generateSpotPlaceFromPhotos(
            planId: planId,
            identityID: identityID,
            photoIDs: photoIDs
        )
        return nonBlank(place?.note)
    }

    /// 端末から選択した動画を S3(protected) へアップロードする。
    /// Web 版と同じく **videoID のみ** を返し、再生時に `planId/videoID` へ解決する。
    /// 長さは `AppState.maxSpotVideoSeconds` 秒以内、MIME は主流動画形式のみ許可。
    func uploadSpotVideo(planId: String, fileURL: URL, mimeType: String) async throws -> String {
        let contentType = mimeType.lowercased()
        let semicolonless = contentType.components(separatedBy: ";").first ?? contentType
        let mimeOk = contentType.hasPrefix("video/") && (
            AppState.allowedSpotVideoMimeTypes.contains(contentType)
                || contentType == "video/*"
                || AppState.allowedSpotVideoMimeTypes.contains(semicolonless)
        )
        if !contentType.isEmpty && !mimeOk {
            throw SpotVideoError.unsupportedFormat
        }

        let durationMs = await readVideoDurationMs(fileURL: fileURL)
        if let durationMs, durationMs > Int64(AppState.maxSpotVideoSeconds) * 1000 {
            throw SpotVideoError.tooLong(currentSeconds: secondsCeil(durationMs))
        }

        let videoId = repo.newId()
        let key = "\(planId)/\(videoId)"
        let ext: String
        if contentType.contains("webm") {
            ext = ".webm"
        } else if contentType.contains("quicktime") || contentType.contains("mov") {
            ext = ".mov"
        } else if contentType.contains("3gpp") {
            ext = ".3gp"
        } else {
            ext = ".mp4"
        }

        let tmp = tempVideoURL(ext: ext)
        do {
            try FileManager.default.copyItem(at: fileURL, to: tmp)
        } catch {
            throw SpotVideoError.unreadable
        }
        defer { try? FileManager.default.removeItem(at: tmp) }

        // コピー後にも長さを再確認（一部端末で直読みが失敗するため）
        if durationMs == nil {
            let copiedMs = await readVideoDurationMs(fileURL: tmp)
            if let copiedMs, copiedMs > Int64(AppState.maxSpotVideoSeconds) * 1000 {
                throw SpotVideoError.tooLong(currentSeconds: secondsCeil(copiedMs))
            }
        }

        let uploadType = contentType.hasPrefix("video/") ? contentType : "video/mp4"
        _ = try await repo.uploadImage(key: key, localFile: tmp, contentType: uploadType)
        return videoId
    }

    /// 動画ファイルの長さ（ミリ秒）を読み取る。取得できなければ nil。
    func readVideoDurationMs(fileURL: URL) async -> Int64? {
        let asset = AVURLAsset(url: fileURL)
        guard let duration = try? await asset.load(.duration) else { return nil }
        let seconds = CMTimeGetSeconds(duration)
        guard seconds.isFinite, seconds >= 0 else { return nil }
        return Int64(seconds * 1000)
    }

    // MARK: - プロフィール

    /// プロフィール関連の状態を初期状態に戻す。
    func clearProfile() {
        profile = nil
        statistics = nil
        avatarUrl = nil
        myPlans = []
        myPoints = nil
        profileError = nil
    }

    /// Web版個人ページと同じ内容(ユーザ情報・統計・自分の旅程・アイコン)を取得。
    /// 自分の旅程は非公開も含めて全て表示するため listMyTripPlans(USER_POOLS) を使う
    /// (公開分だけの listUserTripPlans は他人のページ表示用)。
    func loadProfile() async {
        guard let user = username else { return }
        profileBusy = true
        profileError = nil
        defer { profileBusy = false }
        do {
            let p = try await repo.getUser(username: user)
            profile = p
            statistics = try await repo.getUserStatistics(username: user)
            myPlans = try await repo.listMyTripPlans(username: user)
            myPoints = try await repo.getUserPointResource(username: user)?.currentPoints
            if p?.hasProfileImage == true {
                avatarUrl = try? await repo.getImageUrl(key: "profile", identityId: p?.identityID)
            } else {
                avatarUrl = nil
            }
            refreshNotificationBadge()
        } catch {
            profileError = error.localizedDescription
        }
    }

    // MARK: - AI

    func resetChat() {
        messages = []
        chatError = nil
        aiChannelId = nil
        aiTopicId = nil
        aiOwnername = nil
    }

    func askFirst(destination: String, purpose: String) {
        if isBlankOrNil(destination) || isBlankOrNil(purpose) {
            chatError = "行き先と目的を入力してください"
            return
        }
        if username == nil {
            chatError = "AIアドバイザーを利用するにはログインしてください"
            return
        }
        chatBusy = true
        chatError = nil
        messages.append(ChatMessage(
            fromUser: true,
            text: "行き先: \(destination)\n目的: \(purpose)"
        ))
        Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                guard let keys = try await self.repo.newAIBbs(
                    destination: destination.trimmingCharacters(in: .whitespacesAndNewlines),
                    purpose: purpose.trimmingCharacters(in: .whitespacesAndNewlines)
                ) else {
                    throw ChatFlowError(message: "AIとの相談を開始できませんでした")
                }
                guard let topicId = keys.topicId,
                      let ownername = keys.ownername else {
                    throw ChatFlowError(message: "AIとの相談を開始できませんでした")
                }
                self.aiChannelId = keys.channelId
                self.aiTopicId = topicId
                self.aiOwnername = ownername
                let answer = try await self.repo.waitForNewThemeAnswer(
                    ownername: ownername,
                    topicId: topicId,
                    postId: keys.postId ?? ""
                )
                self.messages.append(ChatMessage(fromUser: false, text: answer))
            } catch {
                self.chatError = error.localizedDescription
            }
            self.chatBusy = false
        }
    }

    func askFollowUp(prompt: String) {
        if isBlankOrNil(prompt) { return }
        guard let channelId = aiChannelId,
              let topicId = aiTopicId,
              let ownername = aiOwnername else {
            chatError = "先に行き先と目的を入力してください"
            return
        }
        if username == nil {
            chatError = "AIアドバイザーを利用するにはログインしてください"
            return
        }
        chatBusy = true
        chatError = nil
        messages.append(ChatMessage(fromUser: true, text: prompt))
        Task { @MainActor [weak self] in
            guard let self else { return }
            do {
                let answer = try await self.repo.askFollowUp(
                    channelId: channelId,
                    ownername: ownername,
                    topicId: topicId,
                    prompt: prompt
                )
                self.messages.append(ChatMessage(fromUser: false, text: answer))
            } catch {
                self.chatError = error.localizedDescription
            }
            self.chatBusy = false
        }
    }
}

// MARK: - 一時ファイル作成（Android の File.createTempFile 相当）

/// AI 解析用の一時ファイル URL を作る（拡張子 .jpg）。
private func makeAiTempFile() -> URL {
    let url = FileManager.default.temporaryDirectory
        .appendingPathComponent("tripqot_ai_\(UUID().uuidString)")
        .appendingPathExtension("jpg")
    FileManager.default.createFile(atPath: url.path, contents: nil)
    return url
}

/// 動画コピー用の一時ファイル URL を作る（指定拡張子）。
private func tempVideoURL(ext: String) -> URL {
    FileManager.default.temporaryDirectory
        .appendingPathComponent("tripqot_video_\(UUID().uuidString)\(ext)")
}
