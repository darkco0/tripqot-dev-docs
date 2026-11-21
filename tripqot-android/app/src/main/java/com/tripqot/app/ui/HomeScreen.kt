package com.tripqot.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tripqot.app.data.model.TripPlanOverview

@Composable
fun HomeScreen(vm: AppViewModel) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Text(
            text = "みんなの旅程",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "tripqot に公開された旅程をチェックできます。",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )

        if (vm.plansBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                CircularProgressIndicator()
                Text("読み込み中…", style = MaterialTheme.typography.bodySmall)
            }
        }

        vm.plansError?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            items(vm.plans) { plan ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val url = "https://app.tripqot.com/${plan.username}/trips/${plan.tripPlanID}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        },
                ) {
                    TripPlanThumbnail(vm, plan)
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = plan.tripPlanName ?: "(無題の旅程)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "by ${plan.displayName ?: plan.username ?: "unknown"}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                        val tags = plan.tripPlanTags?.joinToString(" ") { "#$it" }
                        if (!tags.isNullOrBlank()) {
                            Text(text = tags, style = MaterialTheme.typography.labelSmall)
                        }
                        plan.description?.takeIf { it.isNotBlank() }?.let {
                            Text(text = it, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = "いいね ${plan.likedCount ?: 0}  引用 ${plan.quotedCount ?: 0}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://app.tripqot.com")),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        ) {
            Text("Web版 tripqot を開く")
        }
    }
}

/**
 * 旅程のサムネイル画像。Web版と同じく S3(protected) の
 * `${tripPlanID}/${tripPlanThumbnailID}` を表示する。
 */
@Composable
private fun TripPlanThumbnail(vm: AppViewModel, plan: TripPlanOverview) {
    val thumbId = plan.tripPlanThumbnailID
    val planId = plan.tripPlanID

    val url by produceState<String?>(initialValue = null, planId, thumbId) {
        value = if (!thumbId.isNullOrBlank() && !planId.isNullOrBlank()) {
            vm.imageUrl("$planId/$thumbId", plan.identityID)
        } else {
            null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            thumbId.isNullOrBlank() -> {
                Text("画像なし", style = MaterialTheme.typography.labelSmall)
            }

            url != null -> {
                AsyncImage(
                    model = url,
                    contentDescription = plan.tripPlanName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                CircularProgressIndicator()
            }
        }

        val expenses = plan.tripExpenses
        if (expenses != null && expenses > 0) {
            val unit = plan.tripExpensesUnit ?: ""
            val prefix = if (expenses == 5000) "～" else ""
            val suffix = if (expenses == 100000) "～" else ""
            Text(
                text = "$prefix$unit${"%,d".format(expenses)}$suffix/人",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}
