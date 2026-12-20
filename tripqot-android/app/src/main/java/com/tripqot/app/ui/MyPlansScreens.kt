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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** いいねした旅程一覧(Web版 liked-trip-plans.tsx) */
@Composable
fun LikedPlansScreen(vm: AppViewModel) {
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { vm.loadLikedPlans() }

    // 旅程詳細から戻ったとき: アイテムが載ってから安全な範囲でスクロール復元
    LaunchedEffect(vm.restoreLikedPlansScroll, vm.likedPlans.size) {
        if (!vm.restoreLikedPlansScroll) return@LaunchedEffect
        // 復元先は「画面を離れた時点」の位置(離脱後に一覧が先頭を保存し直しても影響を受けない)
        val target = vm.restoreLikedPlansTargetIndex
        val targetOffset = vm.restoreLikedPlansTargetOffset
        if (target <= 0) {
            vm.clearLikedPlansScrollRestore()
            return@LaunchedEffect
        }
        // 一覧(キャッシュ)が載るまで少し待つ
        var maxIdx = -1
        for (i in 0 until 20) {
            delay(50)
            maxIdx = listState.layoutInfo.totalItemsCount - 1
            if (maxIdx > 0 && maxIdx >= target) break
        }
        if (maxIdx > 0) {
            runCatching {
                listState.scrollToItem(target.coerceIn(0, maxIdx), targetOffset.coerceAtLeast(0))
            }
        }
        vm.clearLikedPlansScrollRestore()
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val maxIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                vm.saveLikedPlansScroll(index.coerceIn(0, maxIdx), offset.coerceAtLeast(0))
            }
    }

    LazyColumn(
        state = listState,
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

        items(vm.likedPlans) { plan ->
            PlanOverviewCard(vm, plan)
        }
    }
}

/** コメントした旅程一覧(Web版 commented-trip-plans.tsx) */
@Composable
fun CommentedPlansScreen(vm: AppViewModel) {
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) { vm.loadCommentedPlans() }

    // 旅程詳細から戻ったとき: アイテムが載ってから安全な範囲でスクロール復元
    LaunchedEffect(vm.restoreCommentedPlansScroll, vm.commentedPlans.size) {
        if (!vm.restoreCommentedPlansScroll) return@LaunchedEffect
        // 復元先は「画面を離れた時点」の位置(離脱後に一覧が先頭を保存し直しても影響を受けない)
        val target = vm.restoreCommentedPlansTargetIndex
        val targetOffset = vm.restoreCommentedPlansTargetOffset
        if (target <= 0) {
            vm.clearCommentedPlansScrollRestore()
            return@LaunchedEffect
        }
        // 一覧(キャッシュ)が載るまで少し待つ
        var maxIdx = -1
        for (i in 0 until 20) {
            delay(50)
            maxIdx = listState.layoutInfo.totalItemsCount - 1
            if (maxIdx > 0 && maxIdx >= target) break
        }
        if (maxIdx > 0) {
            runCatching {
                listState.scrollToItem(target.coerceIn(0, maxIdx), targetOffset.coerceAtLeast(0))
            }
        }
        vm.clearCommentedPlansScrollRestore()
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val maxIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                vm.saveCommentedPlansScroll(index.coerceIn(0, maxIdx), offset.coerceAtLeast(0))
            }
    }

    LazyColumn(
        state = listState,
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
