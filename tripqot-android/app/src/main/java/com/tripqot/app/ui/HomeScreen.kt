package com.tripqot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    // 旅程詳細から戻った時にスクロール位置を復元する(AppViewModel に保存している)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = vm.homeScrollIndex,
        initialFirstVisibleItemScrollOffset = vm.homeScrollOffset,
    )

    var queryInput by remember { mutableStateOf(vm.searchQuery) }
    var searchType by remember { mutableStateOf(vm.searchType) }

    // 検索状態が外部(タブ切替等)で変わったら入力欄も同期する
    LaunchedEffect(vm.searchQuery) { queryInput = vm.searchQuery }

    val searching = vm.searchQuery.isNotBlank()

    // スクロール位置を保存する(戻ってきた時に同じ位置へ復元するため)
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> vm.saveHomeScroll(index, offset) }
    }

    // 下端付近まで到達したら次ページを読み込む(無限スクロール)
    LaunchedEffect(listState, searching) {
        if (searching) return@LaunchedEffect
        snapshotFlow {
            val lastIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastIndex to listState.layoutInfo.totalItemsCount
        }.collect { (lastIndex, total) ->
            if (total > 0 && lastIndex >= total - 3) {
                vm.loadMorePlans()
            }
        }
    }

    fun submitSearch() {
        vm.searchPlans(queryInput, searchType)
    }

    val visiblePlans = if (searching) vm.searchResults else vm.plans
    val errorText = if (searching) {
        vm.searchError
    } else {
        vm.plansError?.takeIf { vm.plans.isEmpty() }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        item {
            Text(
                text = "みんなの旅程",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Text(
                text = "tripqot に公開された旅程をチェックできます。",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // ---- 検索ボックス(キーワード / タグ) ----
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilterChip(
                    selected = searchType == "FREE_WORD",
                    onClick = { searchType = "FREE_WORD" },
                    label = { Text("キーワード") },
                )
                FilterChip(
                    selected = searchType == "TAG",
                    onClick = { searchType = "TAG" },
                    label = { Text("タグ") },
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = queryInput,
                    onValueChange = { queryInput = it },
                    placeholder = {
                        Text(if (searchType == "FREE_WORD") "キーワードで検索" else "タグで検索")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { submitSearch() }) { Text("検索") }
            }
        }

        if (searching) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "「${vm.searchQuery}」の検索結果 ${vm.searchResults.size} 件",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(onClick = {
                        vm.clearSearch()
                        queryInput = ""
                    }) { Text("検索をクリア") }
                }
            }
        }

        if (vm.username != null) {
            item {
                OutlinedButton(
                    onClick = { vm.navigate(AppRoute.TripCreate) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("新しい旅程を作成")
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { vm.navigate(AppRoute.AiChat) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("AIアドバイザーに相談する")
            }
        }

        if (errorText != null) {
            item { ErrorText(errorText) }
        }

        if (searching && vm.searchBusy) {
            item { LoadingRow("検索中…") }
        } else if (!searching && vm.plansBusy && vm.plans.isEmpty()) {
            item { LoadingRow("読み込み中…") }
        }

        if (searching && !vm.searchBusy && vm.searchResults.isEmpty() && vm.searchError == null) {
            item {
                Text(
                    text = "該当する旅程が見つかりませんでした。",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        items(visiblePlans) { plan ->
            PlanCard(vm, plan)
        }

        if (!searching && vm.plansLoadingMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingRow("さらに読み込み中…")
                }
            }
        }

        if (!searching && !vm.plansHasMore && vm.plans.isNotEmpty()) {
            item {
                Text(
                    text = "すべての旅程を表示しました。",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }
}

/** 旅程カード(タイムライン/検索結果で共通) */
@Composable
private fun PlanCard(vm: AppViewModel, plan: com.tripqot.app.data.model.TripPlanOverview) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                vm.navigate(
                    AppRoute.TripDetail(
                        username = plan.username ?: "",
                        tripPlanID = plan.tripPlanID ?: "",
                        accessCode = plan.accessCode,
                    ),
                )
            },
    ) {
        TripPlanThumbnail(
            vm = vm,
            planId = plan.tripPlanID,
            thumbnailId = plan.tripPlanThumbnailID,
            identityID = plan.identityID,
            expenses = plan.tripExpenses,
            expensesUnit = plan.tripExpensesUnit,
            contentDescription = plan.tripPlanName,
        )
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
