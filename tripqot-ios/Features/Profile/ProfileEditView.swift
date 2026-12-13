import SwiftUI

/// プロフィール編集（Android 版 `ui/ProfileEditScreen.kt` を移植）。
/// 表示名・自己紹介・SNS リンクの編集とアイコン画像の変更を行う
/// （Web版 edit-display-name / edit-introduction / edit-sns 相当）。
/// 上部バー/下部タブはシェル `RootView` が持つため、ここは本文のみ。
struct ProfileEditView: View {
    let app: AppState

    @State private var displayName = ""
    @State private var introduction = ""
    @State private var twitter = ""
    @State private var facebook = ""
    @State private var instagram = ""
    @State private var tiktok = ""
    @State private var youtube = ""
    @State private var nicoVideo = ""
    @State private var homepage = ""
    /// アイコン画像の選択ピッカーの表示状態。
    @State private var showGallery = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                // ---- アイコン ----
                avatarRow

                // ---- 表示名 / 自己紹介 ----
                labeledField("表示名", text: $displayName)
                introductionField

                // ---- SNS リンク ----
                Text("SNS リンク")
                    .font(.headline.weight(.bold))

                labeledField("Twitter", text: $twitter)
                labeledField("Facebook", text: $facebook)
                labeledField("Instagram", text: $instagram)
                labeledField("TikTok", text: $tiktok)
                labeledField("YouTube", text: $youtube)
                labeledField("ニコニコ動画", text: $nicoVideo)
                labeledField("ホームページ", text: $homepage)

                // ---- 保存 ----
                saveButton

                if let message = app.profileEditMessage, !message.isEmpty {
                    Text(message)
                        .font(.subheadline)
                        .foregroundStyle(Theme.brand)
                        .onTapGesture { app.clearProfileEditMessage() }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        // 端末標準ピッカーでは EXIF が欠落するため、PhotoKit を直接読むアプリ内ピッカーを使う。
        .fullScreenCover(isPresented: $showGallery) {
            GalleryPhotoPicker(
                maxPhotos: 1,
                title: "アイコン画像を選択",
                onCancel: { showGallery = false },
                onConfirm: { inputs in
                    showGallery = false
                    guard let input = inputs.first else { return }
                    Task { await app.uploadProfileImage(file: input.file) }
                }
            )
        }
        .onAppear { syncFields() }
        // Android の remember(profile) 相当。プロフィール取得/更新のたびに入力欄を初期化する。
        .onChange(of: app.profile) { _, _ in syncFields() }
        .task {
            if app.profile == nil { await app.loadProfile() }
        }
    }

    // MARK: - アイコン

    private var avatarRow: some View {
        HStack(spacing: 16) {
            avatarFrame
            Button {
                showGallery = true
            } label: {
                Text("アイコンを変更")
            }
            .buttonStyle(.bordered)
            .disabled(app.profileEditBusy)
        }
    }

    @ViewBuilder
    private var avatarFrame: some View {
        Group {
            if let urlString = app.avatarUrl, let url = URL(string: urlString) {
                AsyncImage(url: url) { image in
                    image.resizable().scaledToFill()
                } placeholder: {
                    ProgressView()
                }
            } else {
                Image(systemName: "person.fill")
                    .font(.system(size: 40))
                    .foregroundStyle(.secondary)
            }
        }
        .frame(width: 80, height: 80)
        .background(Color(uiColor: .secondarySystemBackground))
        .clipShape(Circle())
    }

    // MARK: - 入力欄

    private func labeledField(_ label: String, text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.footnote)
                .foregroundStyle(.secondary)
            TextField(label, text: text)
                .textFieldStyle(.roundedBorder)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
        }
    }

    private var introductionField: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("自己紹介")
                .font(.footnote)
                .foregroundStyle(.secondary)
            TextField("自己紹介", text: $introduction, axis: .vertical)
                .textFieldStyle(.roundedBorder)
                .lineLimit(3...6)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
        }
    }

    // MARK: - 保存

    private var saveButton: some View {
        Button {
            Task {
                await app.saveProfile(
                    displayName: displayName,
                    introduction: introduction,
                    twitter: twitter,
                    facebook: facebook,
                    instagram: instagram,
                    tiktok: tiktok,
                    youtube: youtube,
                    nicoVideo: nicoVideo,
                    homepage: homepage
                )
            }
        } label: {
            if app.profileEditBusy {
                HStack(spacing: 8) {
                    ProgressView().tint(.white)
                    Text("保存中…")
                }
                .frame(maxWidth: .infinity)
            } else {
                Text("保存").frame(maxWidth: .infinity)
            }
        }
        .buttonStyle(.borderedProminent)
        .tint(Theme.brand)
        .disabled(app.profileEditBusy)
    }

    // MARK: - 入力値の同期

    /// 現在のプロフィール値を入力欄へ反映する。
    private func syncFields() {
        let p = app.profile
        displayName = p?.displayName ?? ""
        introduction = p?.introduction ?? ""
        twitter = p?.linkToTwitter ?? ""
        facebook = p?.linkToFacebook ?? ""
        instagram = p?.linkToInstagram ?? ""
        tiktok = p?.linkToTikTok ?? ""
        youtube = p?.linkToYouTube ?? ""
        nicoVideo = p?.linkToNicoVideo ?? ""
        homepage = p?.linkToHomepage ?? ""
    }
}

#Preview {
    ProfileEditView(app: AppState.shared)
}
