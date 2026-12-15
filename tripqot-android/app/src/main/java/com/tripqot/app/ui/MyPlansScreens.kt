package com.tripqot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** いいねした旅程一覧(Web版 liked-trip-plans.tsx) */
@Composable
fun LikedPlansScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadLikedPlans() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると最新の状態に更新する
            .pullToRefresh(vm.likedPlansBusy) { vm.loadLikedPlans() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "いいねした旅程",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (vm.likedPlansBusy) item { LoadingRow("読み込み中…") }
        vm.likedPlansError?.let { item { ErrorText(it) } }

        if (!vm.likedPlansBusy && vm.likedPlans.isEmpty() && vm.likedPlansError == null) {
            item { Text("いいねした旅程はありません。", style = MaterialTheme.typography.bodySmall) }
        }

        items(vm.visiblePlans(vm.likedPlans)) { plan ->
            PlanOverviewCard(vm, plan)
        }
    }
}

/** コメントした旅程一覧(Web版 commented-trip-plans.tsx) */
@Composable
fun CommentedPlansScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadCommentedPlans() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると最新の状態に更新する
            .pullToRefresh(vm.commentedPlansBusy) { vm.loadCommentedPlans() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "コメントした旅程",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (vm.commentedPlansBusy) item { LoadingRow("読み込み中…") }
        vm.commentedPlansError?.let { item { ErrorText(it) } }

        if (!vm.commentedPlansBusy && vm.commentedPlans.isEmpty() && vm.commentedPlansError == null) {
            item { Text("コメントした旅程はありません。", style = MaterialTheme.typography.bodySmall) }
        }

        items(vm.commentedPlans) { comment ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        vm.navigate(
                            AppRoute.TripDetail(
                                username = comment.ownername ?: "",
                                tripPlanID = comment.tripPlanID ?: "",
                            ),
                        )
                    },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = comment.tripPlanName ?: "(無題の旅程)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "by ${comment.ownername ?: ""}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text(
                        text = "コメント ${comment.commentCount ?: 0}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
