import SwiftUI

/// いいねした旅程一覧。Android 版 `MyPlansScreens.kt`（`LikedPlansScreen`）を移植。
/// 上部バー/タブはシェルが持つため、ここは本文のみ。
struct LikedPlansView: View {
    let app: AppState

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 8) {
                    Text("いいねした旅程")
                        .font(.title2.weight(.bold))

                    if app.likedPlansBusy {
                        LoadingRow()
                    }
                    ErrorText(message: app.likedPlansError)

                    if !app.likedPlansBusy && app.likedPlans.isEmpty && app.likedPlansError == nil {
                        Text("いいねした旅程はありません。")
                            .font(.footnote)
                    }

                    ForEach(Array(app.likedPlans.enumerated()), id: \.element.id) { index, plan in
                        PlanOverviewCard(app: app, plan: plan)
                            .onAppear { app.saveLikedPlansScroll(index: index) }
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .task {
                await app.loadLikedPlans()
                // 旅程詳細などから戻った時だけスクロール位置を復元する
                guard app.restoreLikedPlansScroll else { return }
                app.restoreLikedPlansScroll = false
                let target = app.restoreLikedPlansTargetIndex
                guard target > 0 else { return }
                // 一覧(キャッシュ)が載るまで少し待つ
                for _ in 0..<20 {
                    if target < app.likedPlans.count { break }
                    try? await Task.sleep(nanoseconds: 50_000_000)
                }
                guard target < app.likedPlans.count else { return }
                proxy.scrollTo(app.likedPlans[target].id, anchor: .top)
            }
            .refreshable {
                await app.loadLikedPlans()
            }
        }
    }
}

/// コメントした旅程一覧。Android 版 `MyPlansScreens.kt`（`CommentedPlansScreen`）を移植。
struct CommentedPlansView: View {
    let app: AppState

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 8) {
                    Text("コメントした旅程")
                        .font(.title2.weight(.bold))

                    if app.commentedPlansBusy {
                        LoadingRow()
                    }
                    ErrorText(message: app.commentedPlansError)

                    if !app.commentedPlansBusy && app.commentedPlans.isEmpty && app.commentedPlansError == nil {
                        Text("コメントした旅程はありません。")
                            .font(.footnote)
                    }

                    ForEach(Array(app.commentedPlans.enumerated()), id: \.element.id) { index, comment in
                        CommentedPlanCard(app: app, comment: comment)
                            .onAppear { app.saveCommentedPlansScroll(index: index) }
                    }
                }
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .task {
                await app.loadCommentedPlans()
                // 旅程詳細などから戻った時だけスクロール位置を復元する
                guard app.restoreCommentedPlansScroll else { return }
                app.restoreCommentedPlansScroll = false
                let target = app.restoreCommentedPlansTargetIndex
                guard target > 0 else { return }
                // 一覧(キャッシュ)が載るまで少し待つ
                for _ in 0..<20 {
                    if target < app.commentedPlans.count { break }
                    try? await Task.sleep(nanoseconds: 50_000_000)
                }
                guard target < app.commentedPlans.count else { return }
                proxy.scrollTo(app.commentedPlans[target].id, anchor: .top)
            }
            .refreshable {
                await app.loadCommentedPlans()
            }
        }
    }
}

private struct CommentedPlanCard: View {
    let app: AppState
    let comment: UserComment

    var body: some View {
        Button {
            app.navigate(.tripDetail(
                username: comment.ownername ?? "",
                tripPlanID: comment.tripPlanID ?? "",
                accessCode: nil,
            ))
        } label: {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(comment.tripPlanName ?? "(無題の旅程)")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(.primary)
                    Text("by \(comment.ownername ?? "")")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                Text("コメント \(comment.commentCount ?? 0)")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            .padding(12)
            .frame(maxWidth: .infinity)
            .background(Theme.surfaceLight)
            .clipShape(RoundedRectangle(cornerRadius: 12))
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}

#Preview {
    LikedPlansView(app: AppState.shared)
}
