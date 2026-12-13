import SwiftUI
import Photos
import UIKit
import ImageIO
import UniformTypeIdentifiers

// iOS 版の写真選択。Android 版 `ui/GalleryPhotoPicker.kt`（X / Twitter 風の日ごとマルチセレクト）
// と同じ操作感を SwiftUI + PhotoKit で再現する。
//
// Android は MediaStore の URI を直接読むことで EXIF の GPS を確実に取得する。
// iOS も端末標準の PhotosPicker ではなく PhotoKit の `PHAsset` を直接扱い、
// `requestImageDataAndOrientation` で元画像データ（EXIF 含む）を取り出してから
// 圧縮（最大 2500px / 300KB / JPEG）し、GPS・撮影日時を焼き戻す。

/// 写真の圧縮条件。Android `ui/ImageUtils.kt` の MAX_IMAGE_DIM / MAX_IMAGE_BYTES と同一。
enum PhotoCompressor {
    /// 長辺の最大ピクセル数。
    static let maxDimension: CGFloat = 2500
    /// 目標とする最大バイト数（300KB）。
    static let maxBytes: Int = 300 * 1024

    /// 元画像データを JPEG へ圧縮し、一時ファイル URL を返す。
    /// 圧縮後も元写真の GPS・撮影日時を EXIF として焼き戻す。
    /// 失敗時は nil を返す（呼び出し側で該当写真を除外する）。
    static func compressToTempFile(sourceData: Data, metadata: PhotoMetadataReader.Metadata) -> URL? {
        guard let sourceImage = UIImage(data: sourceData) else { return nil }
        let normalized = normalizedImage(sourceImage, maxDimension: maxDimension)
        guard let cgImage = normalized.cgImage else { return nil }
        return writeJpeg(cgImage: cgImage, metadata: metadata)
    }

    /// EXIF の向きを反映しつつ長辺を maxDimension 以内へ縮小した UIImage を返す。
    private static func normalizedImage(_ image: UIImage, maxDimension: CGFloat) -> UIImage {
        let size = image.size
        let maxSide = max(size.width, size.height)
        let scale = maxSide > maxDimension ? maxDimension / maxSide : 1
        let targetWidth = max(1, (size.width * scale).rounded())
        let targetHeight = max(1, (size.height * scale).rounded())
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: targetWidth, height: targetHeight), format: format)
        // draw(in:) は imageOrientation を反映して描画する（カメラ撮影の回転対策）。
        return renderer.image { _ in
            image.draw(in: CGRect(x: 0, y: 0, width: targetWidth, height: targetHeight))
        }
    }

    /// 品質 0.9 から 0.4 まで段階的に下げ、300KB 以下に収まる JPEG を一時ファイルへ書き出す。
    private static func writeJpeg(cgImage: CGImage, metadata: PhotoMetadataReader.Metadata) -> URL? {
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent("tripqot_photo_\(UUID().uuidString).jpg")
        let properties = exifProperties(metadata)
        var quality = 0.9
        while true {
            guard let destination = CGImageDestinationCreateWithURL(
                url as CFURL, UTType.jpeg.identifier as CFString, 1, nil
            ) else {
                return nil
            }
            var props = properties
            props[kCGImageDestinationLossyCompressionQuality] = quality
            CGImageDestinationAddImage(destination, cgImage, props as CFDictionary)
            guard CGImageDestinationFinalize(destination) else { return nil }
            let size = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? Int) ?? 0
            if size <= maxBytes || quality <= 0.4 { break }
            quality -= 0.1
        }
        return url
    }

    /// GPS・撮影日時を ImageIO のメタデータ辞書へ組み立てる。
    private static func exifProperties(_ metadata: PhotoMetadataReader.Metadata) -> [CFString: Any] {
        var properties: [CFString: Any] = [:]
        var exif: [CFString: Any] = [:]
        if let capturedAt = metadata.capturedAt {
            let formatter = DateFormatter()
            formatter.dateFormat = "yyyy:MM:dd HH:mm:ss"
            formatter.locale = Locale(identifier: "en_US_POSIX")
            formatter.timeZone = TimeZone.current
            let text = formatter.string(from: capturedAt)
            exif[kCGImagePropertyExifDateTimeOriginal] = text
            exif[kCGImagePropertyExifDateTimeDigitized] = text
        }
        if !exif.isEmpty { properties[kCGImagePropertyExifDictionary] = exif }

        var gps: [CFString: Any] = [:]
        if let lat = metadata.latitude, let lng = metadata.longitude,
           lat >= -90, lat <= 90, lng >= -180, lng <= 180 {
            gps[kCGImagePropertyGPSLatitude] = abs(lat)
            gps[kCGImagePropertyGPSLatitudeRef] = lat >= 0 ? "N" : "S"
            gps[kCGImagePropertyGPSLongitude] = abs(lng)
            gps[kCGImagePropertyGPSLongitudeRef] = lng >= 0 ? "E" : "W"
        }
        if !gps.isEmpty { properties[kCGImagePropertyGPSDictionary] = gps }
        return properties
    }
}

// MARK: - PhotoKit からの読み出し

/// ギャラリー(PhotoKit)の写真1件。Android `GalleryImage` 相当。
private struct GalleryAsset: Identifiable {
    let id: String
    let asset: PHAsset
    /// 並び・日付グループ用の撮影日時（無ければ追加日時）。
    let sortDate: Date

    /// 端末タイムゾーンでの暦日（epoch day）。X 風の日ごとグループに使う。
    var dayEpochDay: Int64 {
        let comps = Calendar.current.dateComponents([.year, .month, .day], from: sortDate)
        let startOfDay = Calendar.current.date(from: comps) ?? sortDate
        return Int64(floor(startOfDay.timeIntervalSince1970 / 86_400))
    }
}

/// 日ごとのセクション（Android `GalleryDaySection` 相当）。
private struct GalleryDaySection: Identifiable {
    let id: String
    let label: String
    let assets: [GalleryAsset]
}

/// PhotoKit とのやり取りをまとめた補助（写真一覧の取得・元データの取り出し）。
private enum PhotoLibraryLoader {

    /// 写真ライブラリの読み取り権限を要求する。
    static func requestAuthorization() async -> PHAuthorizationStatus {
        await withCheckedContinuation { continuation in
            PHPhotoLibrary.requestAuthorization(for: .readWrite) { status in
                continuation.resume(returning: status)
            }
        }
    }

    /// 端末のギャラリーから写真を新しい順に取得する（Android `queryGalleryImages` 相当）。
    static func fetchImages(limit: Int = 1000) -> [GalleryAsset] {
        let options = PHFetchOptions()
        options.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
        options.fetchLimit = limit
        let result = PHAsset.fetchAssets(with: .image, options: options)
        var assets: [GalleryAsset] = []
        assets.reserveCapacity(min(result.count, limit))
        result.enumerateObjects { asset, _, _ in
            let sortDate = asset.creationDate ?? asset.modificationDate ?? Date(timeIntervalSince1970: 0)
            assets.append(GalleryAsset(id: asset.localIdentifier, asset: asset, sortDate: sortDate))
        }
        return assets
    }

    /// 1 件の写真の元画像データ（EXIF 含む）を取り出す。
    /// 取得できなければ nil を返す。
    static func requestImageData(for asset: PHAsset) async -> Data? {
        await withCheckedContinuation { continuation in
            let options = PHImageRequestOptions()
            options.isNetworkAccessAllowed = true
            options.version = .current
            options.deliveryMode = .highQualityFormat
            options.resizeMode = .none
            let resumed = ResumeGuard()
            PHImageManager.default().requestImageDataAndOrientation(for: asset, options: options) { data, _, _, _ in
                // 高品質版のコールバックは 1 回だけ採用する。
                guard resumed.tryMark() else { return }
                continuation.resume(returning: data)
            }
        }
    }

    /// サムネイル画像を取得する（グリッド表示用）。
    static func requestThumbnail(for asset: PHAsset, size: CGSize) async -> UIImage? {
        await withCheckedContinuation { continuation in
            let options = PHImageRequestOptions()
            options.isNetworkAccessAllowed = true
            options.deliveryMode = .opportunistic
            options.resizeMode = .fast
            let resumed = ResumeGuard()
            PHImageManager.default().requestImage(for: asset, targetSize: size, contentMode: .aspectFill, options: options) { image, info in
                // opportunistic では低品質→高品質の 2 回呼ばれるため、
                // 高品質（degraded=false）が来たら採用する。
                let degraded = (info?[PHImageResultIsDegradedKey] as? Bool) ?? false
                if degraded { return }
                guard resumed.tryMark() else { return }
                continuation.resume(returning: image)
            }
        }
    }
}

/// 継続を一度だけ再開するための番人（二重 resume 防止）。
private final class ResumeGuard: @unchecked Sendable {
    private var done = false
    private let lock = NSLock()

    func tryMark() -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if done { return false }
        done = true
        return true
    }
}

// MARK: - ピッカー本体

/// 端末ギャラリーの写真を「日ごと」に分けて表示するマルチセレクト（X / Twitter 風）。
/// Android 版 `GalleryPhotoPicker` に対応する。
///
/// 選択を確定すると各写真を圧縮し、EXIF の撮影日時・GPS とともに `[PhotoInput]` として返す。
struct GalleryPhotoPicker: View {

    /// 一度に選べる最大枚数。
    let maxPhotos: Int
    /// 画面上部に出すタイトル。
    var title: String = "写真を選択"
    /// キャンセル時。
    let onCancel: () -> Void
    /// 確定時。圧縮済みの写真入力リストを返す。
    let onConfirm: ([PhotoInput]) -> Void

    @State private var sections: [GalleryDaySection]? = nil
    @State private var loadFailed = false
    /// 選択順を保つ（番号バッジ用）。
    @State private var selectedOrder: [String] = []
    @State private var hitLimit = false
    /// 確定後に写真を圧縮している最中か。
    @State private var building = false

    private var selected: Set<String> { Set(selectedOrder) }

    private let columns = Array(repeating: GridItem(.flexible(), spacing: 2), count: 3)

    var body: some View {
        VStack(spacing: 8) {
            header
            if let sections, !sections.isEmpty {
                hint
            }
            content
        }
        .padding(8)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(Theme.backgroundLight)
        .task { await load() }
    }

    private var header: some View {
        HStack {
            Button("キャンセル") { onCancel() }
            Text(title + (selectedOrder.isEmpty ? "（最大\(maxPhotos)枚）" : "（\(selectedOrder.count)/\(maxPhotos)）"))
                .font(.headline)
                .frame(maxWidth: .infinity)
            Button("決定") { confirm() }
                .disabled(selectedOrder.isEmpty || building)
        }
    }

    private var hint: some View {
        Text(hitLimit
             ? "一度に選べるのは最大\(maxPhotos)枚です"
             : "撮影日ごとに表示。各日の「この日を選択/解除」か、写真をタップ（最大\(maxPhotos)枚）。")
            .font(.caption2)
            .foregroundStyle(hitLimit ? Color.red : Color.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private var content: some View {
        if building {
            VStack(spacing: 8) {
                ProgressView()
                Text("写真を読み込み中…")
                    .font(.footnote)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if loadFailed {
            Text("写真にアクセスできませんでした。端末の設定から写真へのアクセスを許可してください。")
                .font(.footnote)
                .foregroundStyle(Color.red)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        } else if let sections {
            if sections.isEmpty {
                Text("写真がありません。")
                    .font(.footnote)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            } else {
                ScrollView {
                    LazyVGrid(columns: columns, spacing: 2) {
                        ForEach(sections) { section in
                            Section {
                                ForEach(section.assets) { item in
                                    thumbnail(item)
                                }
                            } header: {
                                dayHeader(section)
                            }
                        }
                    }
                }
            }
        } else {
            HStack(spacing: 8) {
                ProgressView()
                Text("写真を読み込み中…")
                    .font(.footnote)
                Spacer()
            }
        }
    }

    private func dayHeader(_ section: GalleryDaySection) -> some View {
        let dayIds = section.assets.map { $0.id }
        let daySelectedCount = dayIds.filter { selected.contains($0) }.count
        let fullySelected = !dayIds.isEmpty && daySelectedCount == dayIds.count
        return HStack {
            Text(section.label)
                .font(.subheadline.weight(.semibold))
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(fullySelected ? "この日を解除" : "この日を選択") {
                toggleDay(dayIds, fullySelected: fullySelected)
            }
            .font(.caption)
        }
        .padding(.vertical, 4)
        .background(Theme.surfaceLight)
        .gridCellAnchor(.leading)
    }

    private func thumbnail(_ item: GalleryAsset) -> some View {
        let isSelected = selected.contains(item.id)
        let order = (selectedOrder.firstIndex(of: item.id) ?? -1) + 1
        return Button {
            toggle(item.id)
        } label: {
            ZStack {
                AssetThumbnail(asset: item.asset)
                if isSelected {
                    Color.black.opacity(0.4)
                    VStack {
                        HStack {
                            Spacer()
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(.white)
                                .padding(4)
                        }
                        Spacer()
                        if order > 0 {
                            HStack {
                                Text("\(order)")
                                    .font(.caption2.bold())
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(Color(hex: 0x1D9BF0))
                                    .clipShape(Capsule())
                                Spacer()
                            }
                            .padding(4)
                        }
                    }
                }
            }
        }
        .buttonStyle(.plain)
        .aspectRatio(1, contentMode: .fill)
        .clipped()
    }

    // MARK: - 操作

    private func toggleDay(_ dayIds: [String], fullySelected: Bool) {
        if fullySelected {
            selectedOrder.removeAll { dayIds.contains($0) }
            hitLimit = false
            return
        }
        let remain = max(maxPhotos - selectedOrder.count, 0)
        if remain <= 0 {
            hitLimit = true
            return
        }
        let current = Set(selectedOrder)
        let notSelected = dayIds.filter { !current.contains($0) }
        let toAdd = notSelected.prefix(remain)
        selectedOrder.append(contentsOf: toAdd)
        hitLimit = toAdd.count < notSelected.count
    }

    private func toggle(_ id: String) {
        if let index = selectedOrder.firstIndex(of: id) {
            selectedOrder.remove(at: index)
            hitLimit = false
        } else if selectedOrder.count >= maxPhotos {
            hitLimit = true
        } else {
            selectedOrder.append(id)
            hitLimit = false
        }
    }

    // MARK: - 読み込み

    private func load() async {
        let status = await PhotoLibraryLoader.requestAuthorization()
        switch status {
        case .authorized, .limited:
            let assets = PhotoLibraryLoader.fetchImages()
            sections = buildSections(assets)
            loadFailed = false
        default:
            sections = []
            loadFailed = true
        }
    }

    private func buildSections(_ assets: [GalleryAsset]) -> [GalleryDaySection] {
        let grouped = Dictionary(grouping: assets, by: { $0.dayEpochDay })
        return grouped
            .sorted { $0.key > $1.key }
            .map { (epochDay, items) in
                GalleryDaySection(
                    id: "day-\(epochDay)",
                    label: GalleryPhotoPicker.formatDayLabel(epochDay),
                    assets: items.sorted { $0.sortDate > $1.sortDate }
                )
            }
    }

    /// Android `formatGalleryDayLabel` と同じラベル（今日 / 昨日 / yyyy年M月d日(E)）。
    private static func formatDayLabel(_ epochDay: Int64) -> String {
        let calendar = Calendar.current
        let day = Date(timeIntervalSince1970: Double(epochDay) * 86_400)
        let today = calendar.startOfDay(for: Date())
        let target = calendar.startOfDay(for: day)
        if calendar.isDate(target, inSameDayAs: today) { return "今日" }
        if let yesterday = calendar.date(byAdding: .day, value: -1, to: today),
           calendar.isDate(target, inSameDayAs: yesterday) {
            return "昨日"
        }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ja_JP")
        formatter.dateFormat = "yyyy年M月d日(E)"
        return formatter.string(from: target)
    }

    // MARK: - 確定（圧縮して [PhotoInput] を返す）

    private func confirm() {
        guard !selectedOrder.isEmpty else { return }
        let order = selectedOrder
        let byId = Dictionary(uniqueKeysWithValues: (sections ?? []).flatMap { $0.assets }.map { ($0.id, $0) })
        building = true
        Task {
            var inputs: [PhotoInput] = []
            for id in order {
                guard let item = byId[id] else { continue }
                guard let data = await PhotoLibraryLoader.requestImageData(for: item.asset) else { continue }
                let meta = readMetadata(from: data)
                guard let file = PhotoCompressor.compressToTempFile(sourceData: data, metadata: meta) else { continue }
                let lastModifiedSec = Int64((item.asset.modificationDate ?? item.sortDate).timeIntervalSince1970)
                inputs.append(PhotoInput(
                    file: file,
                    lastModifiedSec: lastModifiedSec,
                    dateTime: meta.capturedAt,
                    latitude: meta.latitude,
                    longitude: meta.longitude
                ))
            }
            building = false
            onConfirm(inputs)
        }
    }

    /// 元画像データから EXIF（撮影日時・GPS）を読む。
    /// `PhotoMetadataReader` は URL 入力のため、一時ファイル経由で読み出す。
    private func readMetadata(from data: Data) -> PhotoMetadataReader.Metadata {
        let tmp = FileManager.default.temporaryDirectory
            .appendingPathComponent("tripqot_meta_\(UUID().uuidString).jpg")
        do {
            try data.write(to: tmp)
        } catch {
            return PhotoMetadataReader.Metadata(capturedAt: nil, latitude: nil, longitude: nil)
        }
        let meta = PhotoMetadataReader.read(from: tmp)
        try? FileManager.default.removeItem(at: tmp)
        return meta
    }
}

// MARK: - グリッドのサムネイル

/// 1 枚のサムネイルを PhotoKit から読み込んで表示する。
private struct AssetThumbnail: View {
    let asset: PHAsset

    @State private var image: UIImage?

    var body: some View {
        GeometryReader { proxy in
            ZStack {
                Color(white: 0.92)
                if let image {
                    Image(uiImage: image)
                        .resizable()
                        .scaledToFill()
                }
            }
            .frame(width: proxy.size.width, height: proxy.size.height)
            .clipped()
            .task(id: asset.localIdentifier) {
                let size = CGSize(width: proxy.size.width * 2, height: proxy.size.height * 2)
                image = await PhotoLibraryLoader.requestThumbnail(for: asset, size: size)
            }
        }
    }
}
