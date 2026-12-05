package com.tripqot.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.model.TripPlan
import java.net.URLEncoder

/**
 * Web 版の「ルート」相当。
 * 折りたたみで地点一覧を表示し、Google マップのルート(Timeline 風の複数経由)へ渡す。
 */
@Composable
fun TripRouteOverviewMap(plan: TripPlan) {
    val context = LocalContext.current
    val stops = remember(plan.tripPlanID, plan.updatedOn) { collectRouteStops(plan) }
    if (stops.isEmpty()) return

    var expanded by remember(plan.tripPlanID) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ルート",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${stops.size}地点",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "閉じる" else "開く",
                modifier = Modifier.size(20.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                stops.forEachIndexed { index, stop ->
                    Text(
                        text = buildString {
                            append("${index + 1}. ")
                            if (stop.dayLabel.isNotBlank()) append("${stop.dayLabel} ")
                            append(stop.label)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { openGoogleMapsTimeline(context, stops) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Googleマップで開く")
        }
    }
}

private data class RouteStop(
    val label: String,
    val query: String,
    val dayLabel: String,
)

/** 訪問順の地点。写真由来の住所ではなく、地点(ノード)の名称をそのまま使う */
private fun collectRouteStops(plan: TripPlan): List<RouteStop> {
    val out = mutableListOf<RouteStop>()
    plan.routes?.forEachIndexed { dayIndex, route ->
        val dayLabel = "${dayIndex + 1}日目"
        route.spots.orEmpty().forEach { spot ->
            val name = spot.name?.trim().orEmpty()
            val type = spot.spotType.orEmpty()
            if (name.isBlank()) return@forEach
            if (type == "home") return@forEach
            // 自宅・仮地点・ホテル・宿泊施設など、場所を特定できない地点はルート概要から除外
            if (EXCLUDED_NAME_KEYWORDS.any { name.contains(it) }) {
                return@forEach
            }
            // Google マップには地点(ノード)の名称をそのまま渡す
            out.add(RouteStop(label = name, query = name, dayLabel = dayLabel))
            if (out.size >= MAX_ROUTE_STOPS) return out
        }
    }
    return out
}

/** ルート概要から除外する、場所を特定できない地点名のキーワード */
private val EXCLUDED_NAME_KEYWORDS = listOf("自宅", "仮地点", "ホテル", "宿泊施設")

/**
 * Google マップの複数経由ルートを開く(Timeline 風の行程表示)。
 * 地点(ノード)の名称を origin・waypoints・destination に渡す。
 */
private fun openGoogleMapsTimeline(context: android.content.Context, stops: List<RouteStop>) {
    if (stops.isEmpty()) return
    if (stops.size == 1) {
        val q = URLEncoder.encode(stops.first().query, "UTF-8")
        openUrl(context, "https://www.google.com/maps/search/?api=1&query=$q")
        return
    }
    val origin = URLEncoder.encode(stops.first().query, "UTF-8")
    val dest = URLEncoder.encode(stops.last().query, "UTF-8")
    // 起点・終点は必ず含め、中間地点から最大6件を均等に選んで経由地にする
    val waypoints = selectWaypoints(stops.drop(1).dropLast(1), MAX_ROUTE_WAYPOINTS)
        .joinToString("|") { it.query }
    val uri = buildString {
        append("https://www.google.com/maps/dir/?api=1")
        append("&origin=").append(origin)
        append("&destination=").append(dest)
        append("&travelmode=driving")
        if (waypoints.isNotBlank()) {
            append("&waypoints=").append(URLEncoder.encode(waypoints, "UTF-8"))
        }
    }
    openUrl(context, uri)
}

/** 中間地点から最大 [max] 件を均等に間引いて選ぶ（件数が少なければそのまま全件） */
private fun selectWaypoints(stops: List<RouteStop>, max: Int): List<RouteStop> {
    if (stops.size <= max) return stops
    return (0 until max)
        .map { i -> ((i + 1).toLong() * stops.size / (max + 1)).toInt() }
        .distinct()
        .map { idx -> stops[idx.coerceIn(0, stops.size - 1)] }
}

private const val MAX_ROUTE_STOPS = 20
private const val MAX_ROUTE_WAYPOINTS = 6
