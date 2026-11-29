package com.tripqot.app.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.tripqot.app.data.TripLocalCache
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
 * ギャラリー写真の EXIF GPS から作り、端末にキャッシュする(スクロールで再生成しない)。
 * 作成中・失敗(2地点未満)は何も出さない。プル更新で旅程が変わったときだけ作り直す。
 */
@Composable
fun TripRouteOverviewMap(plan: TripPlan) {
    val context = LocalContext.current
    val planId = plan.tripPlanID.orEmpty()
    var points by remember(planId, plan.updatedOn) {
        mutableStateOf<List<TripMapPoint>?>(null)
    }
    var ready by remember(planId, plan.updatedOn) { mutableStateOf(false) }

    LaunchedEffect(planId, plan.updatedOn) {
        if (planId.isBlank()) {
            ready = true
            points = emptyList()
            return@LaunchedEffect
        }
        ready = false
        val resolved = withContext(Dispatchers.IO) {
            val cached = TripLocalCache.loadMapPoints(context, planId, plan.updatedOn)
            if (cached != null) {
                cached.map {
                    TripMapPoint(
                        label = it.label,
                        lat = it.lat,
                        lng = it.lng,
                        dayIndex = it.dayIndex,
                    )
                }
            } else {
                val fresh = resolveTripMapPointsFromPhotos(context, plan)
                if (fresh.size >= 2) {
                    TripLocalCache.saveMapPoints(
                        context = context,
                        planId = planId,
                        planUpdatedOn = plan.updatedOn,
                        points = fresh.map {
                            TripLocalCache.MapPointPayload(
                                label = it.label,
                                lat = it.lat,
                                lng = it.lng,
                                dayIndex = it.dayIndex,
                            )
                        },
                    )
                }
                fresh
            }
        }
        points = resolved
        ready = true
    }

    // 作成中は非表示。作れなかった(0〜1地点)も非表示
    if (!ready) return
    val pts = points.orEmpty()
    if (pts.size < 2) return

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
            val mapKey = pts.joinToString("|") { "${it.lat},${it.lng},${it.label}" }
            val html = remember(mapKey) { buildLeafletHtml(pts) }
            key(mapKey) {
                AndroidView(
                    factory = { ctx ->
                        @SuppressLint("SetJavaScriptEnabled")
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(AndroidColor.parseColor("#e8eef3"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.mixedContentMode =
                                WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(
                                        """
                                        (function(){
                                          if (typeof map !== 'undefined' && map) {
                                            map.invalidateSize(true);
                                            if (window.__fitBounds) {
                                              try {
                                                map.fitBounds(window.__fitBounds, {padding:[28,28]});
                                              } catch(e) {}
                                            }
                                          }
                                        })();
                                        """.trimIndent(),
                                        null,
                                    )
                                }
                            }
                            loadDataWithBaseURL(
                                "https://local.tripqot.map/",
                                html,
                                "text/html",
                                "UTF-8",
                                null,
                            )
                        }
                    },
                    update = { /* 初回 load のみ */ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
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

/**
 * 写真の GPS から Timeline 風の地点列を作る。
 * 優先: 写真 note に埋め込んだギャラリー EXIF → 端末ギャラリー DATE_MODIFIED 照合。
 * 1km 以内は同一地点にまとめ、時刻順に結ぶ。
 */
private fun resolveTripMapPointsFromPhotos(
    context: android.content.Context,
    plan: TripPlan,
): List<TripMapPoint> {
    val photoDay = photoIdToDayIndex(plan)
    val photoLabel = photoIdToSpotLabel(plan)
    val ordered = plan.tripPlanPhotoList.orEmpty()
        .sortedBy { it.lastModifiedOn ?: 0 }
    if (ordered.isEmpty()) return emptyList()

    data class Raw(val lat: Double, val lng: Double, val day: Int, val label: String)

    val raw = mutableListOf<Raw>()
    for (photo in ordered) {
        val id = photo.photoID?.takeIf { it.isNotBlank() } ?: continue
        val geo = parsePhotoGeo(photo.note)
            ?: photo.lastModifiedOn?.toLong()?.let { findGalleryGpsByModifiedSec(context, it) }
            ?: continue
        raw.add(
            Raw(
                lat = geo.first,
                lng = geo.second,
                day = photoDay[id] ?: 0,
                label = photoLabel[id] ?: "撮影地点",
            ),
        )
    }
    if (raw.isEmpty()) return emptyList()

    // 1km 以内は同一地点(代表はクラスタ先頭)
    val clustered = mutableListOf<TripMapPoint>()
    var lastLat: Double? = null
    var lastLng: Double? = null
    for (p in raw) {
        if (lastLat != null && lastLng != null &&
            distanceKm(p.lat, p.lng, lastLat!!, lastLng!!) < 1.0
        ) {
            continue
        }
        clustered.add(TripMapPoint(label = p.label, lat = p.lat, lng = p.lng, dayIndex = p.day))
        lastLat = p.lat
        lastLng = p.lng
        if (clustered.size >= MAX_MAP_POINTS) break
    }
    return clustered
}

private fun photoIdToDayIndex(plan: TripPlan): Map<String, Int> {
    val map = mutableMapOf<String, Int>()
    plan.routes?.forEachIndexed { day, route ->
        route.spots.orEmpty().forEach { spot ->
            spot.photoIDs.orEmpty().forEach { id ->
                if (id.isNotBlank()) map.putIfAbsent(id, day)
            }
        }
    }
    return map
}

private fun photoIdToSpotLabel(plan: TripPlan): Map<String, String> {
    val map = mutableMapOf<String, String>()
    plan.routes?.forEach { route ->
        route.spots.orEmpty().forEach { spot ->
            val label = spot.name?.takeIf { it.isNotBlank() } ?: return@forEach
            val type = spot.spotType.orEmpty()
            if (type == "home" || label == "自宅" || label.startsWith("仮地点")) return@forEach
            spot.photoIDs.orEmpty().forEach { id ->
                if (id.isNotBlank()) map.putIfAbsent(id, label)
            }
        }
    }
    return map
}

/** 簡易ハバーサイン(km) */
private fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = kotlin.math.sin(dLat / 2).let { it * it } +
        kotlin.math.cos(Math.toRadians(lat1)) *
        kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLng / 2).let { it * it }
    return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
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
    // タイルは Carto(CDN) — OSM 公式タイルはアプリ UA で弾かれることがある
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"/>
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
<style>
  html,body{margin:0;padding:0;height:100%;width:100%;overflow:hidden;background:#e8eef3;}
  #map{position:absolute;inset:0;background:#e8eef3;}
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
  const map = L.map('map', {
    zoomControl: true,
    attributionControl: true,
    tap: true
  });
  L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png', {
    maxZoom: 19,
    subdomains: 'abcd',
    attribution: '&copy; OpenStreetMap &copy; CARTO'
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
      .bindPopup('<b>' + p.i + '. ' + String(p.name).replace(/</g,'&lt;') + '</b><br/>' + p.day + '日目');
  });
  if (latlngs.length >= 2) {
    L.polyline(latlngs, { color: '#1a73e8', weight: 4, opacity: 0.85 }).addTo(map);
  }
  function fit() {
    if (latlngs.length === 1) {
      map.setView(latlngs[0], 13);
      window.__fitBounds = null;
    } else if (latlngs.length > 1) {
      window.__fitBounds = latlngs;
      map.fitBounds(latlngs, { padding: [28, 28] });
    }
    map.invalidateSize(true);
  }
  fit();
  setTimeout(fit, 100);
  setTimeout(fit, 400);
  setTimeout(fit, 1000);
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
