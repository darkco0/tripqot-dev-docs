package com.tripqot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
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
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "通知",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (vm.notificationsBusy) {
            item { LoadingRow("通知を読み込み中…") }
        }
        vm.notificationsError?.let { item { ErrorText(it) } }

        if (vm.username == null) {
            item {
                Text("通知を表示するにはログインしてください。", style = MaterialTheme.typography.bodySmall)
            }
            return@LazyColumn
        }

        if (!vm.notificationsBusy && vm.notifications.isEmpty()) {
            item { Text("新しい通知はありません。", style = MaterialTheme.typography.bodySmall) }
        }

        items(vm.notifications) { n ->
            NotificationCard(n)
        }

        item {
            Button(
                onClick = { vm.loadNotifications() },
                enabled = !vm.notificationsBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("再読み込み")
            }
        }
    }
}

@Composable
private fun NotificationCard(n: AppNotification) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = notificationTitle(n),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = n.notifiedOn ?: "",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

private fun notificationTitle(n: AppNotification): String {
    val from = n.fromDisplayName?.takeIf { it.isNotBlank() }
        ?: n.fromUsername?.takeIf { it.isNotBlank() }
        ?: "誰か"
    val plan = n.fromTripPlanName?.takeIf { it.isNotBlank() }
        ?: n.tripPlanName?.takeIf { it.isNotBlank() }
        ?: "旅程"
    return when (n.type) {
        "like" -> "$from さんが「$plan」にいいねしました"
        "quote" -> "$from さんが「$plan」を引用しました"
        "comment" -> "$from さんが「$plan」にコメントしました"
        else -> "$from さんから「$plan」に関する通知"
    }
}
