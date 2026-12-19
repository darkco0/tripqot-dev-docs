package com.tripqot.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.model.AppNotification

@Composable
fun NotificationsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) {
        vm.loadNotifications()
        vm.markNotificationsRead()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると通知を再読み込みする
            .pullToRefresh(vm.notificationsBusy) { vm.loadNotifications() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = t("title_notifications"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (vm.notificationsBusy) {
            item { LoadingRow(t("notif_loading")) }
        }
        vm.notificationsError?.let { item { ErrorText(it) } }

        if (vm.username == null) {
            item {
                Text(t("notif_login"), style = MaterialTheme.typography.bodySmall)
            }
            return@LazyColumn
        }

        if (!vm.notificationsBusy && vm.notifications.isEmpty()) {
            item { Text(t("notif_empty"), style = MaterialTheme.typography.bodySmall) }
        }

        items(vm.notifications) { n ->
            NotificationCard(n, vm)
        }

        item {
            Button(
                onClick = { vm.loadNotifications() },
                enabled = !vm.notificationsBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(t("notif_reload"))
            }
        }
    }
}

@Composable
private fun NotificationCard(n: AppNotification, vm: AppViewModel) {
    // Web版 user-notification.tsx と同じ遷移先(旅程/掲示板トピック)を計算する
    val onClick: (() -> Unit)? = when (n.type) {
        "like", "quote" -> {
            val u = n.username?.takeIf { it.isNotBlank() }
            val id = n.tripPlanID?.takeIf { it.isNotBlank() }
            if (u != null && id != null) ({ vm.navigate(AppRoute.TripDetail(u, id)) }) else null
        }
        "comment" -> {
            val parts = n.fromTripPlanID?.split(":")
            val u = parts?.getOrNull(0)?.takeIf { it.isNotBlank() }
            val id = parts?.getOrNull(1)?.takeIf { it.isNotBlank() }
            if (u != null && id != null) ({ vm.navigate(AppRoute.TripDetail(u, id)) }) else null
        }
        "bbs" -> {
            val parts = n.fromTripPlanID?.split(":")
            val u = parts?.getOrNull(0)?.takeIf { it.isNotBlank() }
            val id = parts?.getOrNull(1)?.takeIf { it.isNotBlank() }
            if (u != null && id != null) {
                ({ vm.openBbsTopicFromNotification(u, id, n.fromTripPlanName ?: "") })
            } else null
        }
        "block" -> {
            // 運営による非公開化。自分の旅程(非公開)の詳細へ遷移する。
            val u = n.username?.takeIf { it.isNotBlank() }
            val id = n.tripPlanID?.takeIf { it.isNotBlank() }
            if (u != null && id != null) ({ vm.navigate(AppRoute.TripDetail(u, id)) }) else null
        }
        "report" -> {
            // 通報通知(運営 admin 宛)。被通報旅程の詳細へ遷移する。
            val parts = n.fromTripPlanID?.split(":")
            val u = parts?.getOrNull(0)?.takeIf { it.isNotBlank() }
            val id = parts?.getOrNull(1)?.takeIf { it.isNotBlank() }
            if (u != null && id != null) ({ vm.navigate(AppRoute.TripDetail(u, id)) }) else null
        }
        else -> null
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(notificationColor(n.type)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = notificationIcon(n.type),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = notificationTitle(n),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = notificationColor(n.type),
                )
                Text(
                    text = notificationBody(n),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val body = notificationDetail(n)
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = formatNotifiedOn(n.notifiedOn),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** 通知の種類(短いラベル) */
@Composable
private fun notificationTitle(n: AppNotification): String = when (n.type) {
    "like" -> t("notif_type_like")
    "quote" -> t("notif_type_quote")
    "comment" -> t("notif_type_comment")
    "bbs" -> t("tab_bbs")
    "block" -> t("title_notices")
    "report" -> t("common_report")
    else -> t("title_notifications")
}

/** 通知の本文(Web版 user-notification.tsx と同様に type と関連データから組み立てる) */
@Composable
private fun notificationBody(n: AppNotification): String {
    val from = notificationFrom(n)
    val plan = n.tripPlanName?.takeIf { it.isNotBlank() }
        ?: n.fromTripPlanName?.takeIf { it.isNotBlank() }
        ?: t("title_trip")
    return when (n.type) {
        "like" -> t("notif_body_like", from, plan)
        "quote" -> t("notif_body_quote", from, n.fromTripPlanName?.takeIf { it.isNotBlank() } ?: plan)
        "comment" -> t("notif_body_comment", from, plan)
        "bbs" -> t("notif_body_bbs", from)
        "block" -> t("notif_body_block", plan)
        "report" -> {
            val target = n.fromTripPlanName?.takeIf { it.isNotBlank() } ?: t("title_trip")
            t("notif_body_report", from, target)
        }
        else -> t("notif_body_default", from, plan)
    }
}

/** 補足の詳細(引用先の旅程名など) */
@Composable
private fun notificationDetail(n: AppNotification): String {
    if (n.type != "quote") return ""
    val quoted = n.tripPlanName?.takeIf { it.isNotBlank() } ?: return ""
    return t("notif_detail_quote", quoted)
}

@Composable
private fun notificationFrom(n: AppNotification): String =
    n.fromDisplayName?.takeIf { it.isNotBlank() }
        ?: n.fromUsername?.takeIf { it.isNotBlank() }
        ?: t("notif_someone")

private fun notificationIcon(type: String?): ImageVector = when (type) {
    "like" -> Icons.Filled.Favorite
    "quote" -> Icons.Filled.FormatQuote
    "comment" -> Icons.Filled.ChatBubbleOutline
    "bbs" -> Icons.Filled.Forum
    "block" -> Icons.Filled.Lock
    "report" -> Icons.Filled.Warning
    else -> Icons.Filled.Notifications
}

private fun notificationColor(type: String?): Color = when (type) {
    "like" -> Color(0xFFE53935)
    "quote" -> Color(0xFF424242)
    "comment" -> Color(0xFF1E88E5)
    "bbs" -> Color(0xFF1E88E5)
    "block" -> Color(0xFFE53935)
    "report" -> Color(0xFFF57C00)
    else -> Color(0xFF616161)
}

/** AWSDateTime(ISO8601) を端末ローカルの "yyyy/MM/dd HH:mm" に整形する */
private fun formatNotifiedOn(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return try {
        java.time.OffsetDateTime.parse(value)
            .atZoneSameInstant(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"))
    } catch (_: Exception) {
        value
    }
}
