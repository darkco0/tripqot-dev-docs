package com.tripqot.app.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tripqot.app.data.PlaceVerifier
import com.tripqot.app.data.model.SpotModel
import com.tripqot.app.data.model.TripPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** マップ上の1地点 */
data class TripMapPoint(
    val label: String,
    val lat: Double,
    val lng: Double,
    val dayIndex: Int,
)

/**
 * 旅程全体のルート概要図(Google Maps Timeline 風)。
 * 地点名・住所をジオコーディングし、番号付きマーカーと折れ線で表示する。
 */
@Composable
fun TripRouteOverviewMap(plan: TripPlan) {
    val context = LocalContext.current
    var points by remember(plan.tripPlanID, plan.updatedOn) {
        mutableStateOf<List<TripMapPoint>?>(null)
    }
    // context は Google マップ起動に使用
    var loading by remember(plan.tripPlanID) { mutableStateOf(true) }
    var error by remember(plan.tripPlanID) { mutableStateOf<String?>(null) }

    LaunchedEffect(plan.tripPlanID, plan.updatedOn) {
        loading = true
        error = null
        val resolved = withContext(Dispatchers.IO) {
            resolveTripMapPoints(plan)
        }
        points = resolved
        loading = false
        if (resolved.isEmpty()) {
            error = "地図に表示できる地点がありません"
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "ルート概要",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = "地図を作成しています…",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                !points.isNullOrEmpty() -> {
                    val html = remember(points) { buildLeafletHtml(points.orEmpty()) }
                    AndroidView(
                        factory = { ctx ->
                            @SuppressLint("SetJavaScriptEnabled")
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = WebViewClient()
                                setBackgroundColor(0x00000000)
                            }
                        },
                        update = { web ->
                            web.loadDataWithBaseURL(
                                "https://tripqot.com/",
                                html,
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Text(
                        text = error ?: "地図を表示できません",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val pts = points
        if (!pts.isNullOrEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${pts.size}地点を地図に表示",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { openGoogleMapsDirections(context, pts) },
                ) {
                    Text("Googleマップで開く", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private suspend fun resolveTripMapPoints(plan: TripPlan): List<TripMapPoint> {
    val spots = collectMapSpots(plan)
    if (spots.isEmpty()) return emptyList()
    val out = mutableListOf<TripMapPoint>()
    for ((day, spot) in spots.take(MAX_MAP_POINTS)) {
        val query = listOfNotNull(
            spot.address?.takeIf { it.isNotBlank() },
            spot.name?.takeIf { it.isNotBlank() },
        ).firstOrNull() ?: continue
        val geo = PlaceVerifier.geocodeQuery(query) ?: continue
        out.add(
            TripMapPoint(
                label = spot.name?.takeIf { it.isNotBlank() } ?: query,
                lat = geo.first,
                lng = geo.second,
                dayIndex = day,
            ),
        )
    }
    return out
}

/** 地図に載せる地点(自宅プレースホルダ等は除外) */
private fun collectMapSpots(plan: TripPlan): List<Pair<Int, SpotModel>> {
    val result = mutableListOf<Pair<Int, SpotModel>>()
    plan.routes?.forEachIndexed { dayIndex, route ->
        route.spots.orEmpty().forEach { spot ->
            val name = spot.name?.trim().orEmpty()
            val type = spot.spotType.orEmpty()
            if (name.isBlank()) return@forEach
            if (type == "home") return@forEach
            if (name == "自宅" || name == "ホテル" || name.startsWith("仮地点")) return@forEach
            // 住所も名前も無いとジオコードできない
            if (spot.address.isNullOrBlank() && name.isBlank()) return@forEach
            result.add(dayIndex to spot)
        }
    }
    return result
}

private fun buildLeafletHtml(points: List<TripMapPoint>): String {
    val arr = JSONArray()
    points.forEachIndexed { i, p ->
        arr.put(
            JSONObject()
                .put("i", i + 1)
                .put("day", p.dayIndex + 1)
                .put("name", p.label)
                .put("lat", p.lat)
                .put("lng", p.lng),
        )
    }
    val pointsJson = arr.toString()
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1"/>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html,body,#map{margin:0;padding:0;height:100%;width:100%;background:#e8eef3;}
  .num-icon{
    background:#1a73e8;color:#fff;border-radius:50%;
    width:28px;height:28px;line-height:28px;text-align:center;
    font:700 13px/28px sans-serif;border:2px solid #fff;
    box-shadow:0 1px 4px rgba(0,0,0,.35);
  }
</style>
</head>
<body>
<div id="map"></div>
<script>
  const points = $pointsJson;
  const map = L.map('map', { zoomControl: true, attributionControl: true });
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 18,
    attribution: '&copy; OpenStreetMap'
  }).addTo(map);
  const latlngs = [];
  points.forEach(function(p) {
    const ll = [p.lat, p.lng];
    latlngs.push(ll);
    const icon = L.divIcon({
      className: '',
      html: '<div class="num-icon">' + p.i + '</div>',
      iconSize: [28, 28],
      iconAnchor: [14, 14]
    });
    L.marker(ll, { icon: icon })
      .addTo(map)
      .bindPopup('<b>' + p.i + '. ' + p.name + '</b><br/>' + p.day + '日目');
  });
  if (latlngs.length >= 2) {
    L.polyline(latlngs, { color: '#1a73e8', weight: 4, opacity: 0.85 }).addTo(map);
  }
  if (latlngs.length === 1) {
    map.setView(latlngs[0], 13);
  } else if (latlngs.length > 1) {
    map.fitBounds(latlngs, { padding: [28, 28] });
  }
</script>
</body>
</html>
""".trimIndent()
}

private fun openGoogleMapsDirections(context: android.content.Context, points: List<TripMapPoint>) {
    if (points.isEmpty()) return
    val origin = "${points.first().lat},${points.first().lng}"
    val dest = "${points.last().lat},${points.last().lng}"
    val waypoints = points.drop(1).dropLast(1).take(8).joinToString("|") { "${it.lat},${it.lng}" }
    val uri = buildString {
        append("https://www.google.com/maps/dir/?api=1")
        append("&origin=").append(URLEncoder.encode(origin, "UTF-8"))
        append("&destination=").append(URLEncoder.encode(dest, "UTF-8"))
        append("&travelmode=driving")
        if (waypoints.isNotBlank()) {
            append("&waypoints=").append(URLEncoder.encode(waypoints, "UTF-8"))
        }
    }
    openUrl(context, uri)
}

private const val MAX_MAP_POINTS = 20
