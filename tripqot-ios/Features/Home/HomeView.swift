import SwiftUI

/// ホーム画面（公開旅程タイムライン）。
/// Android 版 `ui/HomeScreen.kt` の `HomeScreen` / `HomeFeed` を SwiftUI へ移植したもの。
///
/// 本体のみを描画する（上部バー / 下部タブはシェル `RootView` が持つ）。
struct HomeView: View {
    let app: AppState

    @State private var queryInput = ""
    @State private var searchType = "FREE_WORD"
    @State private var showPrefecturePicker = false

    // ---- 現在の並び/検索の判定（Android HomeFeed のフラグに対応） ----

    private var searching: Bool {
        !app.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
    private var recommend: Bool { app.plansOrderBy == "recommend" }
    private var myTab: Bool { app.plansOrderBy == "my" }

    /// 表示対象の旅程（重複を除去）。Android の `visiblePlans` に対応。
    private var visiblePlans: [TripPlanOverview] {
        let base: [TripPlanOverview]
        if searching {
            base = app.searchResults
        } else if recommend {
            base = app.recommendPlans
        } else if myTab {
            base = app.myTabPlans
        } else {
            base = app.plans
        }
        var seen = Set<String>()
        var out: [TripPlanOverview] = []
        // ブロック中ユーザー・通報済みの旅程は除く（App Store 1.2）
        for plan in app.visiblePlans(base) {
            let key: String
            if let id = plan.tripPlanID, !id.isEmpty {
                key = id
            } else {
                key = "\(plan.username ?? "")-\(plan.tripPlanName ?? "")-\(plan.id)"
            }
            if seen.insert(key).inserted {
                out.append(plan)
            }
        }
        return out
    }

    /// 表示中タブに応じたエラーメッセージ（キャッシュがある時は裏での失敗を出さない）。
    private var errorText: String? {
        if searching { return app.searchError }
        if recommend { return app.recommendError }
        if myTab { return app.myTabError }
        guard app.plans.isEmpty, let error = app.plansError else { return nil }
        let lower = error.lowercased()
        if lower.contains("null object reference") || lower.contains("getvalue()") {
            return nil
        }
        return error
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 8) {
                    // ---- タイトル ----
                    Text("みんなの旅程")
                        .font(.title2.bold())
                    Text("tripqot に公開された旅程をチェックできます。")
                        .font(.footnote)
                        .foregroundStyle(.secondary)

                    orderTabs

                    // ---- 検索種別（キーワード / タグ / 都道府県） ----
                    searchTypeRow

                    // ---- 検索入力 ----
                    searchInputRow

                    if searching {
                        searchResultRow
                    }

                    if app.username != nil {
                        Button {
                            app.navigate(.tripCreate)
                        } label: {
                            Text("新しい旅程を作成").frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                    }

                    Button {
                        app.navigate(.aiChat)
                    } label: {
                        Text("AIアドバイザーに相談する").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)

                    ErrorText(message: errorText)

                    // ---- 読み込み中 / 空表示 ----
                    statusRows

                    // ---- 旅程カード ----
                    ForEach(Array(visiblePlans.enumerated()), id: \.element.id) { index, plan in
                        PlanOverviewCard(app: app, plan: plan)
                            .onAppear {
                                app.saveHomeScroll(index: index, offset: 0)
                                if !searching && !recommend && !myTab,
                                   index == visiblePlans.count - 1 {
                                    Task { await app.loadMorePlans() }
                                }
                            }
                    }

                    if !searching && !recommend && !myTab && app.plansLoadingMore {
                        HStack {
                            Spacer()
                            LoadingRow(text: "さらに読み込み中…")
                            Spacer()
                        }
                        .padding(.vertical, 8)
                    }

                    if !searching && !recommend && !myTab
                        && !app.plansHasMore && !app.plans.isEmpty {
                        Text("すべての旅程を表示しました。")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .padding(8)
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .refreshable {
                app.refreshHome()
            }
            // 並びタブ切替ごとに一覧を作り直し、古いスクロール位置を持ち込まない
            .id(app.homeOrderEpoch)
            .task {
                // 初期同期（Android の LaunchedEffect(vm.searchQuery) 相当）
                queryInput = app.searchQuery
                searchType = app.searchType
                // 詳細から戻った初回だけスクロール位置を復元する
                guard app.homeOrderEpoch == 0, app.homeScrollIndex > 0 else { return }
                try? await Task.sleep(nanoseconds: 60_000_000)
                let target = app.homeScrollIndex
                guard target > 0, target < visiblePlans.count else { return }
                proxy.scrollTo(visiblePlans[target].id, anchor: .top)
            }
            .onChange(of: app.searchQuery) { _, newValue in
                queryInput = newValue
            }
        }
        .sheet(isPresented: $showPrefecturePicker) {
            prefecturePicker
        }
    }

    // MARK: - 並び替えタブ（マイ旅程 / 新着 / おすすめ / いいね順 / 引用順）

    private var orderTabs: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                if app.username != nil {
                    chip("マイ旅程", selected: myTab) {
                        Task { await app.setPlansOrder("my") }
                    }
                }
                chip("新着", selected: !recommend && !myTab && app.plansOrderBy == "firstPublishedOn") {
                    Task { await app.setPlansOrder("firstPublishedOn") }
                }
                chip("おすすめ", selected: recommend) {
                    Task {
                        await app.setPlansOrder("recommend")
                        await app.loadRecommendPlans()
                    }
                }
                chip("いいね順", selected: !recommend && !myTab && app.plansOrderBy == "likedCount") {
                    Task { await app.setPlansOrder("likedCount") }
                }
                chip("引用順", selected: !recommend && !myTab && app.plansOrderBy == "quotedCount") {
                    Task { await app.setPlansOrder("quotedCount") }
                }
            }
        }
    }

    private var searchTypeRow: some View {
        HStack(spacing: 8) {
            chip("キーワード", selected: searchType == "FREE_WORD") { searchType = "FREE_WORD" }
            chip("タグ", selected: searchType == "TAG") { searchType = "TAG" }
            Button("都道府県") { showPrefecturePicker = true }
                .font(.footnote)
        }
    }

    private var searchInputRow: some View {
        HStack(spacing: 8) {
            TextField(searchType == "FREE_WORD" ? "キーワードで検索" : "タグで検索", text: $queryInput)
                .textFieldStyle(.roundedBorder)
                .submitLabel(.search)
                .onSubmit { submitSearch() }
            Button("検索") { submitSearch() }
                .buttonStyle(.borderedProminent)
        }
    }

    private var searchResultRow: some View {
        HStack(spacing: 8) {
            Text("「\(app.searchQuery)」の検索結果 \(app.searchResults.count) 件")
                .font(.caption)
            Button("検索をクリア") {
                app.clearSearch()
                queryInput = ""
            }
            .font(.footnote)
        }
    }

    // MARK: - 読み込み中 / 空表示

    @ViewBuilder
    private var statusRows: some View {
        if searching && app.searchBusy && app.searchResults.isEmpty {
            LoadingRow(text: "検索中…")
        } else if recommend && app.recommendBusy && app.recommendPlans.isEmpty {
            LoadingRow(text: "おすすめを読み込み中…")
        } else if myTab && app.myTabBusy && app.myTabPlans.isEmpty {
            LoadingRow(text: "マイ旅程を読み込み中…")
        } else if !searching && !recommend && !myTab && app.plansBusy && app.plans.isEmpty {
            LoadingRow(text: "読み込み中…")
        } else if !searching && !recommend && !myTab
                    && !app.plansBusy && app.plans.isEmpty && app.plansError == nil {
            Text("公開中の旅程がまだありません。")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(8)
        }

        if myTab && !app.myTabBusy && app.myTabPlans.isEmpty && app.myTabError == nil {
            Text("作成した旅程がまだありません。")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(8)
        }

        if searching && !app.searchBusy && app.searchResults.isEmpty && app.searchError == nil {
            Text("該当する旅程が見つかりませんでした。")
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(8)
        }
    }

    // MARK: - 都道府県ピッカー

    private var prefecturePicker: some View {
        NavigationStack {
            List(JapanRegions.searchPrefectures, id: \.self) { pref in
                Button {
                    app.searchPlans(query: pref, type: "PREFECTURE")
                    showPrefecturePicker = false
                } label: {
                    Text(pref)
                        .foregroundStyle(.primary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }
            .navigationTitle("都道府県で探す")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("閉じる") { showPrefecturePicker = false }
                }
            }
        }
    }

    // MARK: - 検索実行

    private func submitSearch() {
        app.searchPlans(query: queryInput, type: searchType)
    }

    // MARK: - FilterChip 相当

    @ViewBuilder
    private func chip(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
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

#Preview {
    HomeView(app: AppState.shared)
}
