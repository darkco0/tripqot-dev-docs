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

/** Web 版ルート一覧と同じく、自宅・仮地点を除いた訪問順の地点 */
private fun collectRouteStops(plan: TripPlan): List<RouteStop> {
    val out = mutableListOf<RouteStop>()
    plan.routes?.forEachIndexed { dayIndex, route ->
        val dayLabel = "${dayIndex + 1}日目"
        route.spots.orEmpty().forEach { spot ->
            val name = spot.name?.trim().orEmpty()
            val type = spot.spotType.orEmpty()
            if (name.isBlank()) return@forEach
            if (type == "home") return@forEach
            // 自宅・仮地点・宿泊プレースホルダはルート概要から除外
            if (
                name == "自宅" ||
                name.startsWith("仮地点") ||
                name == "ホテル" ||
                name == "宿泊施設"
            ) {
                return@forEach
            }
            val address = spot.address
                ?.replace(Regex("""\s*\(https?://[^)]+\)\s*$"""), "")
                ?.trim()
                .orEmpty()
            val query = when {
                address.isNotBlank() -> address
                else -> name
            }
            out.add(RouteStop(label = name, query = query, dayLabel = dayLabel))
            if (out.size >= MAX_ROUTE_STOPS) return out
        }
    }
    return out
}

/**
 * Google マップの複数経由ルートを開く(Timeline 風の行程表示)。
 * 地点名/住所を origin・waypoints・destination に渡す。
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
    val waypoints = stops
        .drop(1)
        .dropLast(1)
        .take(8)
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

private const val MAX_ROUTE_STOPS = 20
