import Foundation
import CoreLocation
import MapKit

/// 座標から近隣の地点名を逆引きする。
/// （Android のリバースジオコーディング相当を `MKLocalSearch` で実現する）
struct ReverseGeocoder {
    func name(for coordinate: CLLocationCoordinate2D) async throws -> String? {
        let request = MKLocalSearch.Request()
        request.region = MKCoordinateRegion(
            center: coordinate,
            latitudinalMeters: 1000,
            longitudinalMeters: 1000
        )
        let response = try await MKLocalSearch(request: request).start()
        return response.mapItems.first?.name
    }
}
