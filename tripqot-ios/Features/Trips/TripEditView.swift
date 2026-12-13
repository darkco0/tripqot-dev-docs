import SwiftUI
import UniformTypeIdentifiers

// MARK: - 旅程の編集画面
//
// Android 版 `ui/TripEditScreen.kt` を SwiftUI へ移植したもの。
// 基本情報・出発日・写真・日程(ルート)・地点・公開設定を編集する。
// 本体のみを描画する（上部バー / 下部タブはシェル `RootView` が持つ）。

struct TripEditView: View {
    let app: AppState
    let username: String
    let planId: String

    // 「保存」ボタンで基本情報もまとめて保存できるよう、入力状態を画面側で保持する
    // （Android の `remember(plan?.updatedOn)` 相当の同期キーを syncedKey で表現）。
    @State private var name = ""
    @State private var tags = ""
    @State private var description = ""
    @State private var expenses = ""
    @State private var unit = ""
    @State private var startAt = ""
    @State private var syncedKey: String?

    private var plan: TripPlan? { app.editPlan }
    private var routes: [RouteModel] { plan?.routes ?? [] }

    var body: some View {
        ScrollView {
            // LazyVStack ではなく VStack を使う: 上部のメッセージ/エラー行が nil↔値で出入り
            // すると LazyVStack の要素同一性が崩れ、スクロールが先頭へ跳ぶ(公開/開始地点/
            // 終了地点を触った時に発生)。VStack は全要素を保持しスクロール位置が安定する。
            VStack(alignment: .leading, spacing: 12) {
                if app.editBusy && plan == nil {
                    LoadingRow(text: "旅程を読み込み中…")
                }
                ErrorText(message: app.editError)
                if let message = app.editMessage {
                    Text(message)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                if let plan {
                    Text("旅程を編集")
                        .font(.title3.weight(.bold))

                    attributesCard
                    startAtCard

                    PlanPhotosCard(app: app, plan: plan)

                    ForEach(Array(routes.enumerated()), id: \.offset) { index, route in
                        RouteEditCard(app: app, plan: plan, routeIndex: index, route: route)
                    }

                    Button {
                        // バックエンドは routeIndex の直後へ挿入する。末尾追加は lastIndex。
                        app.addRoute(routeIndex: routes.indices.last ?? -1)
                    } label: {
                        Text("日程を追加").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)

                    PublishCard(app: app, plan: plan)

                    Button {
                        app.saveEditAndPreview(attributes: attributes(), startAt: startAt.trimmed())
                    } label: {
                        Text("保存してプレビュー").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Theme.brand)
                    .disabled(app.editBusy)
                } else {
                    Text("旅程を読み込めませんでした。")
                        .font(.caption)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        // Android の LaunchedEffect(route) 相当。読み込み直後に編集ロックを取得する。
        .task {
            app.openPlanEdit(owner: username, planId: planId)
            syncFields()
        }
        // 読み込み完了(plan 更新)でローカル入力状態を初期化し直す。
        .onChange(of: app.editPlan) { _, _ in syncFields() }
        // Android の DisposableEffect(route) onDispose 相当。編集ロックを解放する。
        .onDisappear { app.finishEdit() }
    }

    // MARK: - 基本情報カード

    private var attributesCard: some View {
        SectionCard("基本情報") {
            EditField(label: "旅程の名前", text: $name)
            EditField(label: "タグ（カンマ区切り）", text: $tags)
            EditField(label: "説明", text: $description, lines: 2)
            HStack(spacing: 8) {
                EditField(label: "旅費", text: $expenses, numberOnly: true)
                EditField(label: "単位", text: $unit)
            }
            Button {
                app.updatePlanAttributes(attributes: attributes())
            } label: {
                Text("基本情報を保存").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            .disabled(app.editBusy)
        }
    }

    // MARK: - 出発日カード

    private var startAtCard: some View {
        SectionCard("出発日") {
            DatePickerField(
                label: "出発日",
                value: startAt,
                onValueChange: { startAt = $0 },
                enabled: !app.editBusy,
            )
            Button {
                app.updatePlanStartAt(startAt: startAt.trimmed())
            } label: {
                Text("出発日を保存").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            .disabled(app.editBusy)
        }
    }

    // MARK: - 補助

    /// 「保存」ボタンで送る基本情報の属性マップ。
    private func attributes() -> [String: Any?] {
        [
            "tripPlanName": name.trimmed(),
            "tripPlanTags": splitTags(tags),
            "description": description,
            "tripExpenses": Int(expenses),
            "tripExpensesUnit": unit.trimmed(),
        ]
    }

    /// カンマ区切りのタグ文字列を配列へ（空白除去・空要素除外）。
    private func splitTags(_ value: String) -> [String] {
        value.split(separator: ",")
            .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
            .filter { !$0.isEmpty }
    }

    /// plan の更新に合わせて入力状態を同期する（Android の remember(planKey) 相当）。
    /// キーは updatedOn ではなく tripPlanID にする: 公開/保存のたびに updatedOn が変わり
    /// 入力途中の値が初期化されて画面が跳ぶのを防ぐ。
    private func syncFields() {
        let key = app.editPlan?.tripPlanID ?? ""
        if key == syncedKey { return }
        syncedKey = key
        guard let plan = app.editPlan else {
            name = ""; tags = ""; description = ""; expenses = ""; unit = ""; startAt = ""
            return
        }
        name = plan.tripPlanName ?? ""
        tags = plan.tripPlanTags?.joined(separator: ",") ?? ""
        description = plan.description ?? ""
        expenses = plan.tripExpenses.map { String($0) } ?? ""
        unit = plan.tripExpensesUnit ?? ""
        startAt = plan.startAt ?? ""
    }
}

// MARK: - 写真カード

/// 旅程の写真の追加・サムネイル設定・削除・メモ編集（Android `PlanPhotosCard` 相当）。
private struct PlanPhotosCard: View {
    let app: AppState
    let plan: TripPlan

    @State private var selected: Set<String> = []
    @State private var showGallery = false
    @State private var noteText = ""

    private var photos: [String] {
        plan.tripPlanPhotoList?.compactMap { $0.photoID } ?? []
    }

    private var singlePhotoID: String? {
        selected.count == 1 ? selected.first : nil
    }

    private var singlePhotoNote: String {
        guard let id = singlePhotoID,
              let p = plan.tripPlanPhotoList?.first(where: { $0.photoID == id }) else { return "" }
        return PhotoGeo.photoNoteForDisplay(p.note)
    }

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 4), count: 3)

    var body: some View {
        SectionCard("写真") {
            if photos.isEmpty {
                Text("まだ写真がありません。")
                    .font(.caption2)
            } else {
                LazyVGrid(columns: columns, spacing: 4) {
                    ForEach(photos, id: \.self) { photoId in
                        photoCell(photoId)
                    }
                }
            }

            if !selected.isEmpty {
                Text("\(selected.count)枚を選択中")
                    .font(.caption2)
                HStack(spacing: 8) {
                    Button {
                        if let id = selected.first { app.setTripPlanThumbnail(photoID: id) }
                        selected = []
                    } label: {
                        Text("サムネイルに設定").font(.footnote).frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .disabled(app.editBusy || selected.count != 1)

                    Button {
                        app.deleteTripPlanPhotos(photoIDs: Array(selected))
                        selected = []
                    } label: {
                        Text("削除").font(.footnote).frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .disabled(app.editBusy)
                }

                if let photoId = singlePhotoID {
                    EditField(label: "写真のメモ", text: $noteText, lines: 2)
                    Button {
                        app.setTripPlanPhotoNote(photoID: photoId, note: noteText)
                    } label: {
                        Text("メモを保存").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Theme.brand)
                    .disabled(app.editBusy)
                }
            }

            Button {
                showGallery = true
            } label: {
                Text("写真を追加").frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .disabled(app.editBusy)

            Text("写真をタップして選択し、サムネイル設定または削除ができます。")
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .fullScreenCover(isPresented: $showGallery) {
            GalleryPhotoPicker(
                maxPhotos: 40,
                title: "写真を選択",
                onCancel: { showGallery = false },
                onConfirm: { inputs in
                    showGallery = false
                    if !inputs.isEmpty {
                        app.uploadTripPlanPhotos(files: inputs.map { $0.file })
                    }
                },
            )
        }
        .onChange(of: selected) { _, _ in noteText = singlePhotoNote }
        .onChange(of: plan) { _, _ in
            selected = []
            noteText = ""
        }
    }

    private func photoCell(_ photoId: String) -> some View {
        let isSelected = selected.contains(photoId)
        return Color.clear
            .aspectRatio(1, contentMode: .fit)
            .overlay {
                S3ImageView(
                    app: app,
                    key: "\(plan.tripPlanID ?? "")/\(photoId)",
                    identityID: plan.identityID,
                    contentDescription: plan.tripPlanName,
                )
            }
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .contentShape(Rectangle())
            .onTapGesture {
                if isSelected { selected.remove(photoId) } else { selected.insert(photoId) }
            }
            .overlay {
                if isSelected {
                    ZStack {
                        RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.4))
                        Text("✓ 選択")
                            .font(.caption2)
                            .foregroundStyle(.white)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                }
            }
            .overlay(alignment: .topLeading) {
                if photoId == plan.tripPlanThumbnailID {
                    Text("サムネ")
                        .font(.caption2)
                        .foregroundStyle(.white)
                        .padding(.horizontal, 4)
                        .padding(.vertical, 2)
                        .background(Color.black.opacity(0.6))
                }
            }
    }
}

// MARK: - 日程(ルート)カード

/// 1 日分の日程と地点の一覧、地点編集シート（Android `RouteEditCard` 相当）。
private struct RouteEditCard: View {
    let app: AppState
    let plan: TripPlan
    let routeIndex: Int
    let route: RouteModel

    @State private var editingSpot: Int?

    private var spots: [SpotModel] { route.spots ?? [] }

    var body: some View {
        SectionCard {
            HStack {
                Text("\(routeIndex + 1)日目")
                    .font(.subheadline.weight(.bold))
                Spacer()
                if (plan.routes?.count ?? 0) > 1 {
                    Button {
                        app.deleteRoute(routeIndex: routeIndex)
                    } label: {
                        Text("この日を削除").font(.footnote)
                    }
                    .disabled(app.editBusy)
                }
            }

            // 先頭(既存地点の前)にも追加できるよう spotIndex=-1 を渡す
            if spots.isEmpty {
                Button {
                    app.addSpot(routeIndex: routeIndex, spotIndex: -1)
                } label: {
                    Text("+ 地点を追加").frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
                .disabled(app.editBusy)
            }

            ForEach(Array(spots.enumerated()), id: \.offset) { i, spot in
                spotRow(index: i, spot: spot)
            }
        }
        .sheet(isPresented: Binding(
            get: { editingSpot != nil },
            set: { if !$0 { editingSpot = nil } },
        )) {
            if let idx = editingSpot, spots.indices.contains(idx) {
                SpotEditSheet(
                    app: app,
                    plan: plan,
                    routeIndex: routeIndex,
                    spotIndex: idx,
                    spot: spots[idx],
                    allPhotoIDs: plan.tripPlanPhotoList?.compactMap { $0.photoID } ?? [],
                    onDismiss: { editingSpot = nil },
                )
            }
        }
    }

    @ViewBuilder
    private func spotRow(index i: Int, spot: SpotModel) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: 4) {
                Button {
                    editingSpot = i
                } label: {
                    HStack(spacing: 8) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(spot.name ?? "(名称未設定)")
                                .font(.subheadline.weight(.semibold))
                            let sub = spotSubtitle(spot)
                            if !sub.isEmpty {
                                Text(sub).font(.caption2).foregroundStyle(.secondary)
                            }
                            Text("▶ タップしてこの地点を編集")
                                .font(.caption.weight(.bold))
                                .foregroundStyle(Theme.brand)
                        }
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.body.weight(.semibold))
                            .foregroundStyle(Theme.brand)
                    }
                    .padding(.horizontal, 10)
                    .padding(.vertical, 10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Theme.primaryContainerLight.opacity(0.45))
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .buttonStyle(.plain)

                if spots.count > 1 {
                    Button {
                        app.deleteSpot(routeIndex: routeIndex, spotIndex: i)
                    } label: {
                        Text("削除").font(.footnote)
                    }
                    .disabled(app.editBusy)
                }
            }

            // 各地点の直後に「+」を置き、任意位置へ地点を挿入できるようにする
            Button {
                app.addSpot(routeIndex: routeIndex, spotIndex: i)
            } label: {
                Text("+ この地点の後に追加").font(.footnote).frame(maxWidth: .infinity)
            }
            .buttonStyle(.plain)
            .disabled(app.editBusy || spots.count >= AppState.maxSpotNum)

            Divider().padding(.vertical, 4)
        }
    }

    /// 到着-出発 / 交通手段のサブ表示。
    private func spotSubtitle(_ spot: SpotModel) -> String {
        let time = [spot.arrivalTime, spot.departureTime]
            .compactMap { value -> String? in
                guard let value, !value.trimmed().isEmpty else { return nil }
                return value
            }
            .joined(separator: "-")
        let transport = transportationLabel(spot.transportation)
        return [time, transport]
            .filter { !$0.trimmed().isEmpty }
            .joined(separator: " / ")
    }
}

// MARK: - 地点編集シート

/// 地点の編集ダイアログ（Android `SpotEditDialog` 相当）。写真・AI 認識・動画も扱う。
private struct SpotEditSheet: View {
    let app: AppState
    let plan: TripPlan
    let routeIndex: Int
    let spotIndex: Int
    let spot: SpotModel
    let allPhotoIDs: [String]
    let onDismiss: () -> Void

    @Environment(\.dismiss) private var dismiss

    @State private var name: String
    @State private var arrival: String
    @State private var departure: String
    @State private var note: String
    @State private var transportation: String
    @State private var transportationNote: String
    @State private var address: String
    @State private var nearestStation: String
    @State private var budget: String
    @State private var budgetUnit: String
    @State private var open: String
    @State private var close: String
    @State private var selectedPhotos: [String]
    @State private var videos: [String]
    @State private var videoInput = ""
    @State private var videoError: String?
    @State private var aiGenerating = false
    @State private var aiError: String?
    @State private var uploadingVideo = false
    @State private var uploadingPhotos = false
    @State private var showGallery = false
    @State private var showingVideoImporter = false

    init(
        app: AppState,
        plan: TripPlan,
        routeIndex: Int,
        spotIndex: Int,
        spot: SpotModel,
        allPhotoIDs: [String],
        onDismiss: @escaping () -> Void,
    ) {
        self.app = app
        self.plan = plan
        self.routeIndex = routeIndex
        self.spotIndex = spotIndex
        self.spot = spot
        self.allPhotoIDs = allPhotoIDs
        self.onDismiss = onDismiss
        _name = State(initialValue: spot.name ?? "")
        _arrival = State(initialValue: spot.arrivalTime ?? "")
        _departure = State(initialValue: spot.departureTime ?? "")
        _note = State(initialValue: spot.note ?? "")
        _transportation = State(initialValue: spot.transportation ?? "")
        _transportationNote = State(initialValue: spot.transportationNote ?? "")
        _address = State(initialValue: spot.address ?? "")
        _nearestStation = State(initialValue: spot.nearestStation ?? "")
        _budget = State(initialValue: spot.budget.map { String($0) } ?? "")
        _budgetUnit = State(initialValue: spot.budgetUnit ?? "")
        _open = State(initialValue: spot.businessHourOpen ?? "")
        _close = State(initialValue: spot.businessHourClose ?? "")
        let initialPhotos = spot.photoIDs?.filter { !$0.trimmed().isEmpty } ?? []
        if !initialPhotos.isEmpty {
            _selectedPhotos = State(initialValue: initialPhotos)
        } else {
            let thumb = (spot.thumbnailID?.trimmed().isEmpty == false) ? spot.thumbnailID : nil
            _selectedPhotos = State(initialValue: thumb.map { [$0] } ?? [])
        }
        _videos = State(initialValue: Array(SpotVideo.parseList(spot.videos).prefix(SpotVideo.maxVideos)))
    }

    private var canAddVideo: Bool { videos.count < SpotVideo.maxVideos }
    private var remainingPhotoSlots: Int { max(AppState.maxSpotPhotoNum - selectedPhotos.count, 0) }

    private var planPhotos: [String] {
        dedupeStrings(app.editPlan?.tripPlanPhotoList?.compactMap { $0.photoID } ?? allPhotoIDs)
    }

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 4), count: 3)

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 8) {
                    EditField(label: "名称", text: $name)

                    HStack(spacing: 8) {
                        TimePickerField(label: "到着", value: arrival, onValueChange: { arrival = $0 })
                        TimePickerField(label: "出発", value: departure, onValueChange: { departure = $0 })
                    }

                    Text("交通手段").font(.caption)
                    transportationChips

                    EditField(label: "移動のメモ", text: $transportationNote, lines: 2)
                    EditField(label: "住所", text: $address)
                    EditField(label: "最寄り駅", text: $nearestStation)

                    HStack(spacing: 8) {
                        EditField(label: "予算", text: $budget, numberOnly: true)
                        EditField(label: "単位", text: $budgetUnit)
                    }

                    HStack(spacing: 8) {
                        TimePickerField(label: "開店", value: open, onValueChange: { open = $0 })
                        TimePickerField(label: "閉店", value: close, onValueChange: { close = $0 })
                    }

                    EditField(label: "地点のメモ", text: $note, lines: 2)

                    photosSection
                    aiSection
                    videosSection
                }
                .padding(16)
            }
            .navigationTitle("地点を編集")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("キャンセル") {
                        onDismiss()
                        dismiss()
                    }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") { save() }
                }
            }
        }
        .fullScreenCover(isPresented: $showGallery) { gallery }
        .fileImporter(
            isPresented: $showingVideoImporter,
            allowedContentTypes: [.movie],
            allowsMultipleSelection: false,
        ) { result in
            handleVideoResult(result)
        }
    }

    // MARK: 交通手段

    private var transportationChips: some View {
        let keys = Array(transportationLabels.keys).sorted()
        return VStack(alignment: .leading, spacing: 4) {
            ForEach(Array(keys.chunked(2)), id: \.self) { rowKeys in
                HStack(spacing: 4) {
                    ForEach(rowKeys, id: \.self) { key in
                        FilterChip(
                            label: transportationLabels[key] ?? key,
                            selected: transportation == key,
                        ) {
                            transportation = (transportation == key) ? "" : key
                        }
                    }
                }
            }
        }
    }

    // MARK: 写真セクション

    @ViewBuilder
    private var photosSection: some View {
        Text("写真（\(selectedPhotos.count)/\(AppState.maxSpotPhotoNum)枚）")
            .font(.caption.weight(.bold))

        Button {
            if remainingPhotoSlots > 0 { showGallery = true }
        } label: {
            Text(uploadingPhotos
                 ? "写真を追加中…"
                 : (remainingPhotoSlots <= 0 ? "写真は上限です" : "アルバムから追加"))
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.bordered)
        .disabled(uploadingPhotos || remainingPhotoSlots <= 0)

        Text("端末のアルバムから直接追加できます（撮影日ごとに表示）。下の一覧は旅程に既にある写真からの選択です。")
            .font(.caption2)
            .foregroundStyle(.secondary)

        if planPhotos.isEmpty {
            Text("まだ旅程の写真がありません。「アルバムから追加」で追加できます。")
                .font(.caption2)
        } else {
            LazyVGrid(columns: columns, spacing: 4) {
                ForEach(planPhotos, id: \.self) { photoId in
                    planPhotoCell(photoId)
                }
            }
        }
    }

    private func planPhotoCell(_ photoId: String) -> some View {
        let isSelected = selectedPhotos.contains(photoId)
        return Color.clear
            .aspectRatio(1, contentMode: .fit)
            .overlay {
                S3ImageView(
                    app: app,
                    key: photoKey(photoId),
                    identityID: plan.identityID,
                )
            }
            .clipShape(RoundedRectangle(cornerRadius: 6))
            .contentShape(Rectangle())
            .onTapGesture { toggleSpotPhoto(photoId) }
            .overlay {
                if isSelected {
                    ZStack {
                        RoundedRectangle(cornerRadius: 6).fill(Color.black.opacity(0.4))
                        Text("✓")
                            .font(.caption2)
                            .foregroundStyle(.white)
                    }
                    .clipShape(RoundedRectangle(cornerRadius: 6))
                }
            }
    }

    // MARK: AI 認識セクション

    @ViewBuilder
    private var aiSection: some View {
        Button {
            runAiRecognition()
        } label: {
            Text(aiGenerating ? "AI認識中…" : "AIで認識（地点名・小記など）")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .tint(Theme.brand)
        .disabled(selectedPhotos.isEmpty || aiGenerating || uploadingPhotos)

        Text("選択した写真をもとに、地点名・旅行小記・住所などをAIが記入します。ボタンを押したときだけ実行されます。")
            .font(.caption2)
            .foregroundStyle(.secondary)

        if let aiError {
            Text(aiError)
                .font(.caption2)
                .foregroundStyle(.red)
        }
    }

    // MARK: 動画セクション

    @ViewBuilder
    private var videosSection: some View {
        Text("動画（\(videos.count)/\(SpotVideo.maxVideos)）")
            .font(.caption.weight(.bold))

        Text("1地点につき1本まで。端末アップロードは\(SpotVideo.maxSeconds)秒以内（MP4 / MOV / WebM / 3GP など）。")
            .font(.caption2)
            .foregroundStyle(.secondary)

        ForEach(videos, id: \.self) { video in
            HStack {
                Text(SpotVideo.label(video))
                    .font(.caption2)
                    .lineLimit(1)
                Spacer()
                Button {
                    videos = []
                    videoError = nil
                } label: {
                    Text("削除").font(.footnote)
                }
            }
        }

        if canAddVideo {
            HStack(spacing: 4) {
                EditField(label: "YouTube/TikTokのURL", text: $videoInput)
                Button("追加") { addVideoURL() }
                    .font(.footnote)
            }
            Button {
                videoError = nil
                guard !isBlank(plan.tripPlanID) else { return }
                showingVideoImporter = true
            } label: {
                Text(uploadingVideo
                     ? "アップロード中…"
                     : "端末から動画をアップロード（\(SpotVideo.maxSeconds)秒以内）")
                    .font(.footnote)
            }
            .buttonStyle(.bordered)
            .disabled(uploadingVideo || isBlank(plan.tripPlanID))
        } else {
            Text("別の動画にする場合は、先に削除してください。")
                .font(.caption2)
                .foregroundStyle(.secondary)
        }

        if let videoError {
            Text(videoError)
                .font(.caption2)
                .foregroundStyle(.red)
        }
    }

    // MARK: 操作

    private func save() {
        app.saveSpot(routeIndex: routeIndex, spotIndex: spotIndex, values: [
            "spotId": spot.spotId,
            "name": name.trimmed(),
            "arrivalTime": arrival.trimmed(),
            "departureTime": departure.trimmed(),
            "note": note,
            "transportation": transportation,
            "transportationNote": transportationNote,
            "address": address,
            "nearestStation": nearestStation,
            "budget": Int(budget),
            "budgetUnit": budgetUnit,
            "businessHourOpen": open,
            "businessHourClose": close,
            "spotType": spot.spotType ?? "",
            "photoIDs": selectedPhotos,
            "thumbnailID": selectedPhotos.first ?? "",
            "videos": SpotVideo.join(Array(videos.prefix(SpotVideo.maxVideos))),
        ])
        onDismiss()
        dismiss()
    }

    private func toggleSpotPhoto(_ photoId: String) {
        if selectedPhotos.contains(photoId) {
            selectedPhotos.removeAll { $0 == photoId }
        } else if selectedPhotos.count < AppState.maxSpotPhotoNum {
            selectedPhotos.append(photoId)
        }
    }

    private func photoKey(_ photoId: String) -> String? {
        guard let pid = plan.tripPlanID, !pid.trimmed().isEmpty else { return nil }
        return "\(pid)/\(photoId)"
    }

    private func addVideoURL() {
        let v = videoInput.trimmed()
        if v.hasPrefix("http://") || v.hasPrefix("https://") {
            videos = [v]
            videoInput = ""
            videoError = nil
        } else {
            videoError = "http(s) の URL を入力してください"
        }
    }

    // MARK: AI 認識

    private func runAiRecognition() {
        if selectedPhotos.isEmpty || aiGenerating { return }
        aiGenerating = true
        aiError = nil
        Task {
            let place = await app.generateSpotPlaceFromPhotos(
                planId: plan.tripPlanID,
                identityID: plan.identityID,
                photoIDs: selectedPhotos,
            )
            if let place {
                // AI / GPS 認識結果を地点名・小記・住所・最寄り駅へ反映する（値が来たら上書き）
                if let n = place.name, !isBlank(n) {
                    name = String(n.prefix(AppState.maxSpotNameLength))
                }
                if let n = place.note, !isBlank(n) { note = n }
                if let a = place.address, !isBlank(a) { address = a }
                if let s = place.nearestStation, !isBlank(s) { nearestStation = s }
                if let o = place.businessHourOpen, !isBlank(o) { open = o }
                if let c = place.businessHourClose, !isBlank(c) { close = c }
                if isBlank(name) && !isBlank(address) {
                    let head = (address.components(separatedBy: ",").first ?? "")
                        .trimmed()
                    name = String(head.prefix(AppState.maxSpotNameLength))
                }
                var filled: [String] = []
                if !isBlank(name) { filled.append("地点名") }
                if !isBlank(address) { filled.append("住所") }
                if !isBlank(nearestStation) { filled.append("最寄り駅") }
                if !isBlank(note) { filled.append("小記") }
                if isBlank(name) && isBlank(address) && isBlank(nearestStation) {
                    aiError = "小記のみ取得できました。GPS付きの写真でもう一度試すか、地点名を手入力してください。"
                } else if !filled.isEmpty {
                    aiError = nil
                }
            } else {
                aiError = PhotoAiRecognizer.isConfigured
                    ? "AI認識に失敗しました。GPS付きの写真で再試行するか、地点名を手入力してください。"
                    : "AI認識が設定されていません"
            }
            aiGenerating = false
        }
    }

    // MARK: ギャラリー（アルバム直接追加）

    private var gallery: some View {
        GalleryPhotoPicker(
            maxPhotos: max(remainingPhotoSlots, 1),
            title: "地点に追加する写真",
            onCancel: { showGallery = false },
            onConfirm: { inputs in
                showGallery = false
                if inputs.isEmpty { return }
                let take = Array(inputs.prefix(remainingPhotoSlots))
                let files = take.map { $0.file }
                let gpsList: [(Double, Double)?] = take.map { input in
                    if let lat = input.latitude, let lng = input.longitude { return (lat, lng) }
                    return nil
                }
                Task {
                    uploadingPhotos = true
                    aiError = nil
                    do {
                        let newIds = try await app.uploadTripPlanPhotosSuspend(files: files, gpsList: gpsList)
                        selectedPhotos = Array(dedupeStrings(selectedPhotos + newIds).prefix(AppState.maxSpotPhotoNum))
                    } catch {
                        aiError = error.localizedDescription
                    }
                    uploadingPhotos = false
                }
            },
        )
    }

    // MARK: 動画アップロード

    private func handleVideoResult(_ result: Result<[URL], Error>) {
        switch result {
        case .failure(let error):
            videoError = error.localizedDescription
        case .success(let urls):
            guard let url = urls.first else { return }
            guard let pid = plan.tripPlanID, !pid.trimmed().isEmpty else { return }
            if !canAddVideo {
                videoError = "1つの地点に登録できる動画は\(SpotVideo.maxVideos)本までです。先に削除してください。"
                return
            }
            Task {
                uploadingVideo = true
                videoError = nil
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                do {
                    let mime = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "video/mp4"
                    let id = try await app.uploadSpotVideo(planId: pid, fileURL: url, mimeType: mime)
                    videos = [id]
                } catch {
                    videoError = error.localizedDescription
                }
                uploadingVideo = false
            }
        }
    }
}

// MARK: - 公開設定カード

/// 公開レベル・開始/終了地点・時間の非表示（Android `PublishCard` 相当）。
/// 保存ボタンは持たず、項目変更時に自動保存する。
private struct PublishCard: View {
    let app: AppState
    let plan: TripPlan

    @State private var accessLevel: String
    @State private var startSpotID: String
    @State private var endSpotID: String
    @State private var isHideTime: Bool
    @State private var picking: PickTarget?

    private enum PickTarget: String, Identifiable {
        case start, end
        var id: String { rawValue }
    }

    private struct FlatSpot: Identifiable {
        let id: String
        let name: String
        var displayName: String { isBlank(name) ? id : name }
    }

    init(app: AppState, plan: TripPlan) {
        self.app = app
        self.plan = plan
        _accessLevel = State(initialValue: plan.accessLevel ?? "private")
        _startSpotID = State(initialValue: plan.publicSettings?.startSpotID ?? "")
        _endSpotID = State(initialValue: plan.publicSettings?.endSpotID ?? "")
        _isHideTime = State(initialValue: plan.publicSettings?.isHideTime ?? false)
    }

    private var flatSpots: [FlatSpot] {
        (plan.routes ?? []).flatMap { $0.spots ?? [] }.compactMap { s in
            guard let id = s.spotId else { return nil }
            return FlatSpot(id: id, name: s.name ?? "")
        }
    }

    private func name(for id: String) -> String {
        flatSpots.first { $0.id == id }?.name ?? ""
    }

    var body: some View {
        SectionCard("公開設定") {
            let startName = name(for: startSpotID)
            let endName = name(for: endSpotID)

            HStack(spacing: 4) {
                FilterChip(label: "非公開", selected: accessLevel == "private") {
                    accessLevel = "private"; autoSave(level: "private")
                }
                FilterChip(label: "限定公開", selected: accessLevel == "limited") {
                    accessLevel = "limited"; autoSave(level: "limited")
                }
                FilterChip(label: "公開", selected: accessLevel == "public") {
                    accessLevel = "public"; autoSave(level: "public")
                }
            }

            HStack(spacing: 8) {
                Button {
                    picking = .start
                } label: {
                    Text("開始: \(isBlank(startName) ? "未設定" : startName)")
                        .font(.footnote)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)

                Button {
                    picking = .end
                } label: {
                    Text("終了: \(isBlank(endName) ? "未設定" : endName)")
                        .font(.footnote)
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }

            Toggle(isOn: Binding(
                get: { isHideTime },
                set: { isHideTime = $0; autoSave(hideTime: $0) },
            )) {
                Text("時間を非表示").font(.subheadline)
            }
        }
        .sheet(item: $picking) { target in
            NavigationStack {
                List(flatSpots) { s in
                    Button {
                        pick(s.id, target)
                    } label: {
                        Text(s.displayName)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
                .navigationTitle(target == .start ? "開始地点を選択" : "終了地点を選択")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("閉じる") { picking = nil }
                    }
                }
            }
        }
        .onAppear { sync() }
        .onChange(of: plan) { _, _ in sync() }
    }

    private func sync() {
        accessLevel = plan.accessLevel ?? "private"
        startSpotID = plan.publicSettings?.startSpotID ?? ""
        endSpotID = plan.publicSettings?.endSpotID ?? ""
        isHideTime = plan.publicSettings?.isHideTime ?? false
    }

    private func pick(_ id: String, _ target: PickTarget) {
        if target == .start {
            startSpotID = id
            autoSave(startId: id)
        } else {
            endSpotID = id
            autoSave(endId: id)
        }
        picking = nil
    }

    /// いずれかの項目を変更した時点で自動保存する（Android `autoSave` 相当）。
    private func autoSave(level: String? = nil, startId: String? = nil, endId: String? = nil, hideTime: Bool? = nil) {
        let lvl = level ?? accessLevel
        let sid = startId ?? startSpotID
        let eid = endId ?? endSpotID
        let ht = hideTime ?? isHideTime
        app.publishPlan(
            accessLevel: lvl,
            startSpotID: sid,
            startSpotName: name(for: sid),
            endSpotID: eid,
            endSpotName: name(for: eid),
            isHideTime: ht,
        )
    }
}

// MARK: - 共通部品（この画面内で使う小さなヘルパ）

/// カード枠（Android Card + Column(padding 12) 相当）。
private struct SectionCard<Content: View>: View {
    private let title: String?
    private let content: Content

    init(_ title: String? = nil, @ViewBuilder content: () -> Content) {
        self.title = title
        self.content = content()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let title {
                Text(title).font(.subheadline.weight(.bold))
            }
            content
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Theme.surfaceLight)
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

/// OutlinedTextField 相当のラベル付き入力欄。
private struct EditField: View {
    let label: String
    @Binding var text: String
    var lines: Int = 1
    var numberOnly = false

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
            if lines <= 1 {
                TextField(label, text: $text)
                    .textFieldStyle(.roundedBorder)
                    .keyboardType(numberOnly ? .numberPad : .default)
                    .autocorrectionDisabled()
            } else {
                TextField(label, text: $text, axis: .vertical)
                    .lineLimit(lines...max(lines, 4))
                    .textFieldStyle(.roundedBorder)
                    .autocorrectionDisabled()
            }
        }
        .onChange(of: text) { _, newValue in
            guard numberOnly else { return }
            let filtered = newValue.filter { $0.isNumber }
            if filtered != newValue { text = filtered }
        }
    }
}

/// FilterChip 相当のチップ。
private struct FilterChip: View {
    let label: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(.footnote)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(selected ? Theme.primaryContainerLight : Theme.surfaceLight)
                .foregroundStyle(selected ? Theme.brand : Color.primary)
                .clipShape(Capsule())
                .overlay(
                    Capsule().stroke(selected ? Theme.brand : Color.gray.opacity(0.35), lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }
}

// MARK: - ファイル内ヘルパ

/// 文字列が nil または空白のみかどうか（Kotlin の `isNullOrBlank()` 相当）。
private func isBlank(_ s: String?) -> Bool {
    guard let s else { return true }
    return s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
}

/// 重複を除去し、最初の出現順を保つ。
private func dedupeStrings(_ array: [String]) -> [String] {
    var seen = Set<String>()
    var out: [String] = []
    for value in array where seen.insert(value).inserted { out.append(value) }
    return out
}

private extension String {
    /// 前後の空白を除去した文字列。
    func trimmed() -> String {
        trimmingCharacters(in: .whitespacesAndNewlines)
    }
}

private extension Array {
    /// 指定件数ごとの配列に分割する（Android `chunked` 相当）。
    func chunked(_ size: Int) -> [[Element]] {
        guard size > 0 else { return [] }
        return stride(from: 0, to: count, by: size).map {
            Array(self[$0..<Swift.min($0 + size, count)])
        }
    }
}

#Preview {
    TripEditView(app: AppState.shared, username: "me", planId: "sample")
}
