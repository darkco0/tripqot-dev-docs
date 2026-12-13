import SwiftUI

/// 旅程の新規作成画面。
/// Android 版 `ui/TripCreateScreen.kt`（TripCreateScreen / ManualTripCreateForm / QuickCreateFromPhotos）を
/// SwiftUI へ移植したもの。
///
/// 上部バー / 下部タブはシェル `RootView` が持つため、ここは本文のみを描画する。
struct TripCreateView: View {
    let app: AppState

    // スマホでは写真から作るのが主な導線のため、既定で「写真から作成」を開く
    @State private var mode = 1

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("新しい旅程を作成")
                    .font(.title2.weight(.bold))

                // 作成モードの切替（写真から / 手動）
                HStack(spacing: 8) {
                    ModeButton(label: "写真から作成", selected: mode == 1) { mode = 1 }
                    ModeButton(label: "手動で作成", selected: mode == 0) { mode = 0 }
                }

                if mode == 0 {
                    ManualTripCreateForm(app: app)
                } else {
                    QuickCreateFromPhotos(app: app)
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// MARK: - モード切替ボタン

/// 選択中は強調ボタン、非選択は枠線ボタンで表示するトグル（Android `ModeButton` 相当）。
private struct ModeButton: View {
    let label: String
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Group {
            if selected {
                Button(action: action) {
                    Text(label).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .tint(Theme.brand)
            } else {
                Button(action: action) {
                    Text(label).frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered)
            }
        }
    }
}

// MARK: - 手動作成フォーム

/// 名前・日程・出発日などを入力して旅程を作成する（Android `ManualTripCreateForm` 相当）。
private struct ManualTripCreateForm: View {
    let app: AppState

    @State private var name = ""
    @State private var days = "1"
    @State private var startAt = defaultStartAtDate()
    @State private var expenses = ""
    @State private var expensesUnit = "円"
    @State private var description = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            TextField("旅程の名前", text: $name)
                .textFieldStyle(.roundedBorder)

            // 宿泊数（数字のみ許可）
            TextField("宿泊数（0=日帰り、最大\(AppState.maxDayNum)泊）", text: $days)
                .textFieldStyle(.roundedBorder)
                .keyboardType(.numberPad)
                .onChange(of: days) { _, newValue in
                    let filtered = newValue.filter { $0.isNumber }
                    if filtered != days { days = filtered }
                }

            DatePickerField(label: "出発日", value: startAt) { startAt = $0 }

            // 旅費（任意・数字のみ許可）
            TextField("旅費（任意）", text: $expenses)
                .textFieldStyle(.roundedBorder)
                .keyboardType(.numberPad)
                .onChange(of: expenses) { _, newValue in
                    let filtered = newValue.filter { $0.isNumber }
                    if filtered != expenses { expenses = filtered }
                }

            TextField("通貨単位", text: $expensesUnit)
                .textFieldStyle(.roundedBorder)

            // 説明（任意・複数行）
            VStack(alignment: .leading, spacing: 4) {
                Text("説明（任意）")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                TextEditor(text: $description)
                    .frame(minHeight: 88)
                    .overlay(
                        RoundedRectangle(cornerRadius: 8)
                            .stroke(Color.gray.opacity(0.35), lineWidth: 1)
                    )
            }

            ErrorText(message: app.createError)

            Button {
                app.createTripPlan(req: NewTripPlanRequest(
                    name: name,
                    days: Int(days) ?? 0,
                    startAt: startAt.trimmingCharacters(in: .whitespacesAndNewlines),
                    expenses: Int(expenses),
                    expensesUnit: expensesUnit.trimmingCharacters(in: .whitespacesAndNewlines),
                    description: description.trimmingCharacters(in: .whitespacesAndNewlines),
                ))
            } label: {
                Text(app.createBusy ? "作成中…" : "作成する")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            .disabled(app.createBusy || app.username == nil)

            if app.username == nil {
                Text("旅程を作成するにはログインしてください。")
                    .font(.footnote)
                    .foregroundStyle(.red)
            }
        }
    }
}

// MARK: - 写真からのクイック作成

/// ギャラリーから写真をまとめて選び、AI（撮影日時・GPS・画像内容）とネット検索の照合で
/// 旅程を自動生成し、完了後に非公開で自動保存する（Android `QuickCreateFromPhotos` 相当）。
///
/// 作成中はこの画面に留まって完了を待つ（画面を離れると処理は中断される）。
/// 不要な地点は作成後の旅程編集画面から削除できる。
private struct QuickCreateFromPhotos: View {
    let app: AppState

    @State private var showGallery = false
    // 地点のメモ（旅行小記）を AI で自動生成するか。既定はオン（生成する）。
    @State private var autoNote = true

    var body: some View {
        Group {
            if app.quickCreatedPlanId != nil {
                completed
            } else {
                instructions
            }
        }
        // 端末標準ピッカーでは GPS が常にマスクされるため、PhotoKit を直接読むアプリ内ピッカーを使う。
        // 全画面表示にして親のスクロールと分離する（Android の全画面 Dialog 相当）。
        .fullScreenCover(isPresented: $showGallery) {
            GalleryPhotoPicker(
                maxPhotos: AppState.maxQuickCreatePhotos,
                title: "写真を選択",
                onCancel: { showGallery = false },
                onConfirm: { inputs in
                    showGallery = false
                    // 選択と同時に生成を開始する（スマホらしくタップ数を減らす）
                    if !inputs.isEmpty {
                        app.startQuickCreateFromPhotos(inputs: inputs, generateNote: autoNote)
                    }
                }
            )
        }
    }

    // MARK: 完了カード

    private var completed: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("旅程を非公開で作成しました")
                .font(.headline.weight(.bold))
            Text("写真の撮影日時・位置情報と内容から、地点と紹介文を自動で入力しました。" +
                "不要な地点は旅程の編集画面から削除できます。")
                .font(.footnote)
                .foregroundStyle(.secondary)
            Button {
                app.openQuickCreatedPlan()
            } label: {
                Text("旅程を見る").frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .tint(Theme.brand)
            Button {
                app.clearQuickCreate()
            } label: {
                Text("別の写真で作成").frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
        }
    }

    // MARK: 説明と操作

    private var instructions: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text("ギャラリーから写真をまとめて選ぶと、撮影日時と位置情報、写真の内容から場所を判定し、" +
                "ネット検索で照合したうえで、非公開の旅程を自動で作成します。" +
                "対応する旅程は最大\(AppState.maxDayNum)泊（\(AppState.maxDayNum + 1)日間）までです。" +
                "作成には少し時間がかかります。完了するまでこの画面でお待ちください" +
                "（他の画面へ移動すると作成は中断されます）。")
                .font(.footnote)
                .foregroundStyle(.secondary)

            Text("※ 写真から旅程を自動作成するには、端末の写真への読み取り許可への同意が必要です。" +
                "下のボタンを押すと許可の確認が表示されます。" +
                "許可いただけない場合、撮影日時・位置情報の取得や旅程の自動生成はできません。")
                .font(.caption)
                .foregroundStyle(.red)

            Text("一度に選べる写真は最大\(AppState.maxQuickCreatePhotos)枚です。" +
                "それ以上の写真は、作成後の旅程編集画面から追加できます。")
                .font(.caption)
                .foregroundStyle(Theme.brand)

            // AI による地点のメモ自動生成のオン/オフ（既定オン）。外すとメモは生成せず自分で書ける。
            Toggle(isOn: $autoNote) {
                Text("地点のメモを AI で自動生成する")
                    .font(.subheadline)
            }
            .tint(Theme.brand)
            .disabled(app.quickCreateBusy)

            Text("外すと、地点名・住所・最寄り駅などは自動入力しますが、メモは生成しません" +
                "（メモは自分で自由に書けます）。")
                .font(.caption2)
                .foregroundStyle(.secondary)

            Button {
                showGallery = true
            } label: {
                Text("写真を選択（最大\(AppState.maxQuickCreatePhotos)枚）")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered)
            .disabled(app.quickCreateBusy)

            if app.quickCreateBusy {
                HStack(spacing: 8) {
                    ProgressView()
                    Text(app.quickCreateMessage ?? "写真を読み込み中…")
                        .font(.footnote)
                }
                ProgressView(value: Double(app.quickCreateProgress))
                    .frame(maxWidth: .infinity)
                Text("作成が終わるまでこの画面を離れないでください。移動すると処理が中断されます。")
                    .font(.caption2)
                    .foregroundStyle(.red)
            }

            ErrorText(message: app.quickCreateError)

            if app.username == nil {
                Text("旅程を作成するにはログインしてください。")
                    .font(.footnote)
                    .foregroundStyle(.red)
            }
        }
    }
}

// MARK: - 補助

/// 今日の日付を "yyyy-MM-dd" で返す（Android `LocalDate.now().toString()` 相当）。
private func defaultStartAtDate() -> String {
    let comps = Calendar.current.dateComponents([.year, .month, .day], from: Date())
    return String(format: "%04d-%02d-%02d", comps.year ?? 0, comps.month ?? 0, comps.day ?? 0)
}

#Preview {
    TripCreateView(app: AppState.shared)
}
