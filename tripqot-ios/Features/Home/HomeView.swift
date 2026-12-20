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
        for plan in base {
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
                    Text(t("home_title"))
                        .font(.title2.bold())
                    Text(t("home_subtitle"))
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
                            Text(t("home_create_trip")).frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                    }

                    Button {
                        app.navigate(.aiChat)
                    } label: {
                        Text(t("home_ask_ai")).frame(maxWidth: .infinity)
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
                            LoadingRow(text: t("home_load_more"))
                            Spacer()
                        }
                        .padding(.vertical, 8)
                    }

                    if !searching && !recommend && !myTab
                        && !app.plansHasMore && !app.plans.isEmpty {
                        Text(t("home_end"))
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
                // 旅程詳細などから戻った時だけスクロール位置を復元する
                guard app.restoreHomeScroll else { return }
                app.restoreHomeScroll = false
                let target = app.restoreHomeTargetIndex
                guard target > 0 else { return }
                // 一覧(キャッシュ)が載るまで少し待つ
                for _ in 0..<20 {
                    if target < visiblePlans.count { break }
                    try? await Task.sleep(nanoseconds: 50_000_000)
                }
                guard target < visiblePlans.count else { return }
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
                    chip(t("home_tab_my"), selected: myTab) {
                        Task { await app.setPlansOrder("my") }
                    }
                }
                chip(t("home_tab_new"), selected: !recommend && !myTab && app.plansOrderBy == "firstPublishedOn") {
                    Task { await app.setPlansOrder("firstPublishedOn") }
                }
                chip(t("home_tab_recommend"), selected: recommend) {
                    Task {
                        await app.setPlansOrder("recommend")
                        await app.loadRecommendPlans()
                    }
                }
                chip(t("home_tab_liked"), selected: !recommend && !myTab && app.plansOrderBy == "likedCount") {
                    Task { await app.setPlansOrder("likedCount") }
                }
                chip(t("home_tab_quoted"), selected: !recommend && !myTab && app.plansOrderBy == "quotedCount") {
                    Task { await app.setPlansOrder("quotedCount") }
                }
            }
        }
    }

    private var searchTypeRow: some View {
        HStack(spacing: 8) {
            chip(t("home_search_keyword"), selected: searchType == "FREE_WORD") { searchType = "FREE_WORD" }
            chip(t("home_search_tag"), selected: searchType == "TAG") { searchType = "TAG" }
            Button(t("home_search_prefecture")) { showPrefecturePicker = true }
                .font(.footnote)
        }
    }

    private var searchInputRow: some View {
        HStack(spacing: 8) {
            TextField(searchType == "FREE_WORD" ? t("home_search_ph_keyword") : t("home_search_ph_tag"), text: $queryInput)
                .textFieldStyle(.roundedBorder)
                .submitLabel(.search)
                .onSubmit { submitSearch() }
            Button(t("home_search_action")) { submitSearch() }
                .buttonStyle(.borderedProminent)
        }
    }

    private var searchResultRow: some View {
        HStack(spacing: 8) {
            Text(t("home_search_result", app.searchQuery, app.searchResults.count))
                .font(.caption)
            Button(t("home_search_clear")) {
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
            LoadingRow(text: t("home_searching"))
        } else if recommend && app.recommendBusy && app.recommendPlans.isEmpty {
            LoadingRow(text: t("home_recommend_loading"))
        } else if myTab && app.myTabBusy && app.myTabPlans.isEmpty {
            LoadingRow(text: t("home_my_loading"))
        } else if !searching && !recommend && !myTab && app.plansBusy && app.plans.isEmpty {
            LoadingRow(text: t("common_loading"))
        } else if !searching && !recommend && !myTab
                    && !app.plansBusy && app.plans.isEmpty && app.plansError == nil {
            Text(t("home_empty"))
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(8)
        }

        if myTab && !app.myTabBusy && app.myTabPlans.isEmpty && app.myTabError == nil {
            Text(t("home_my_empty"))
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(8)
        }

        if searching && !app.searchBusy && app.searchResults.isEmpty && app.searchError == nil {
            Text(t("home_search_empty"))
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
            .navigationTitle(t("home_prefecture_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(t("common_close")) { showPrefecturePicker = false }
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
