import SwiftUI

/// アプリ起動直後のルートビュー（Hello World スケルトン）。
/// 今後、認証状態に応じて認証フロー / ホーム（写真のタイムライン）へ分岐させる。
struct RootView: View {
    var body: some View {
        NavigationStack {
            VStack(spacing: 16) {
                Image(systemName: "airplane")
                    .font(.system(size: 56))
                    .foregroundStyle(.tint)
                Text("tripqot")
                    .font(.largeTitle.bold())
                Text("旅の記録を、写真から。")
                    .foregroundStyle(.secondary)
            }
            .padding()
            .navigationTitle("tripqot")
        }
    }
}

#Preview {
    RootView()
}
