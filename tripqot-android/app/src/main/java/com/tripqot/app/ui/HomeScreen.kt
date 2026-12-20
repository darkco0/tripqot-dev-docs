package com.tripqot.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Web版 Constant.ts の PREFECTURES と同じ都道府県リスト(検索用) */
private val PREFECTURES = com.tripqot.app.data.JapanRegions.SEARCH_PREFECTURES

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    // タブ切替ごとに一覧 Compose を作り直し、古いスクロール index を持ち込まない
    key(vm.homeOrderEpoch) {
        HomeFeed(vm = vm, restoreScroll = vm.restoreHomeScroll)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeFeed(vm: AppViewModel, restoreScroll: Boolean) {
    // タブ切替後は常に先頭。詳細から戻った初回だけ homeScroll* を復元する
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = 0,
        initialFirstVisibleItemScrollOffset = 0,
    )

    var queryInput by remember { mutableStateOf(vm.searchQuery) }
    var searchType by remember { mutableStateOf(vm.searchType) }
    var showPrefecturePicker by remember { mutableStateOf(false) }

    LaunchedEffect(vm.searchQuery) { queryInput = vm.searchQuery }

    val searching = vm.searchQuery.isNotBlank()
    val recommend = vm.plansOrderBy == "recommend"
    val myTab = vm.plansOrderBy == "my"

    fun submitSearch() {
        vm.searchPlans(queryInput, searchType)
    }

    val visiblePlans = when {
        searching -> vm.searchResults
        recommend -> vm.recommendPlans
        myTab -> vm.myTabPlans
        else -> vm.plans
    }.distinctBy {
        it.tripPlanID?.takeIf { id -> id.isNotBlank() }
            ?: "${it.username}:${it.tripPlanName}:${it.hashCode()}"
    }

    // 詳細から戻ったとき: アイテムが載ってから安全な範囲でスクロール復元
    LaunchedEffect(restoreScroll, visiblePlans.size) {
        if (!restoreScroll) return@LaunchedEffect
        // 復元先は「ホームを離れた時点」の位置(離脱後に一覧が先頭を保存し直しても影響を受けない)
        val target = vm.restoreHomeTargetIndex
        val targetOffset = vm.restoreHomeTargetOffset
        if (target <= 0) {
            vm.clearHomeScrollRestore()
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
        vm.clearHomeScrollRestore()
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                val maxIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                vm.saveHomeScroll(index.coerceIn(0, maxIdx), offset.coerceAtLeast(0))
            }
    }

    LaunchedEffect(myTab, vm.username) {
        if (myTab && vm.username != null) vm.loadMyTabPlans()
    }

    LaunchedEffect(listState, searching, recommend, myTab) {
        if (searching || recommend || myTab) return@LaunchedEffect
        snapshotFlow {
            val lastIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastIndex to listState.layoutInfo.totalItemsCount
        }.collect { (lastIndex, total) ->
            // ヘッダーだけの空一覧では追記しない(page=2 だけ載る事故防止)
            if (vm.plans.isEmpty() || vm.plansBusy) return@collect
            if (total > 0 && lastIndex >= total - 3) {
                vm.loadMorePlans()
            }
        }
    }
    val errorText = when {
        searching -> vm.searchError
        recommend -> vm.recommendError
        myTab -> vm.myTabError
        // キャッシュがある時は裏での失敗を赤文字で出さない
        else -> vm.plansError?.takeIf { vm.plans.isEmpty() }
            ?.takeUnless { it.contains("null object reference", ignoreCase = true) }
            ?.takeUnless { it.contains("getValue()", ignoreCase = true) }
    }
    // 表示中のタブに応じた読み込み中フラグ(プル・トゥ・リフレッシュのインジケータに使う)
    val listBusy = when {
        searching -> vm.searchBusy
        recommend -> vm.recommendBusy
        myTab -> vm.myTabBusy
        else -> vm.plansBusy
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 一覧の先頭で下に引っ張ると最新の状態に更新する
            .pullToRefresh(listBusy) { vm.refreshHome() },
    ) {
        item {
            Text(
                text = t("home_title"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Text(
                text = t("home_subtitle"),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // ---- 並び替えタブ(マイ旅程/新着/おすすめ/いいね順/引用順) ----
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                if (vm.username != null) {
                    FilterChip(
                        selected = myTab,
                        onClick = { vm.setPlansOrder("my") },
                        label = { Text(t("home_tab_my")) },
                    )
                }
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "firstPublishedOn",
                    onClick = { vm.setPlansOrder("firstPublishedOn") },
                    label = { Text(t("home_tab_new")) },
                )
                FilterChip(
                    selected = recommend,
                    onClick = { vm.setPlansOrder("recommend"); vm.loadRecommendPlans() },
                    label = { Text(t("home_tab_recommend")) },
                )
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "likedCount",
                    onClick = { vm.setPlansOrder("likedCount") },
                    label = { Text(t("home_tab_liked")) },
                )
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "quotedCount",
                    onClick = { vm.setPlansOrder("quotedCount") },
                    label = { Text(t("home_tab_quoted")) },
                )
            }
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
                    label = { Text(t("home_search_keyword")) },
                )
                FilterChip(
                    selected = searchType == "TAG",
                    onClick = { searchType = "TAG" },
                    label = { Text(t("home_search_tag")) },
                )
                TextButton(onClick = { showPrefecturePicker = true }) { Text(t("home_search_prefecture")) }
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
                        Text(
                            if (searchType == "FREE_WORD") t("home_search_ph_keyword")
                            else t("home_search_ph_tag"),
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { submitSearch() }) { Text(t("home_search_action")) }
            }
        }

        // ---- 国(ハッシュタグ)のプリセットタグは表示しない ----

        if (searching) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = t("home_search_result", vm.searchQuery, vm.searchResults.size),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(onClick = {
                        vm.clearSearch()
                        queryInput = ""
                    }) { Text(t("home_search_clear")) }
                }
            }
        }

        if (vm.username != null) {
            item {
                OutlinedButton(
                    onClick = { vm.navigate(AppRoute.TripCreate) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(t("home_create_trip"))
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { vm.navigate(AppRoute.AiChat) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(t("home_ask_ai"))
            }
        }

        if (errorText != null) {
            item { ErrorText(errorText) }
        }

        // キャッシュや既存一覧がある時はフル画面の読み込み行を出さない
        if (searching && vm.searchBusy && vm.searchResults.isEmpty()) {
            item { LoadingRow(t("home_searching")) }
        } else if (recommend && vm.recommendBusy && vm.recommendPlans.isEmpty()) {
            item { LoadingRow(t("home_recommend_loading")) }
        } else if (myTab && vm.myTabBusy && vm.myTabPlans.isEmpty()) {
            item { LoadingRow(t("home_my_loading")) }
        } else if (!searching && !recommend && !myTab && vm.plansBusy && vm.plans.isEmpty()) {
            item { LoadingRow(t("common_loading")) }
        } else if (!searching && !recommend && !myTab &&
            !vm.plansBusy && vm.plans.isEmpty() && vm.plansError == null
        ) {
            item {
                Text(
                    text = t("home_empty"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        if (myTab && !vm.myTabBusy && vm.myTabPlans.isEmpty() && vm.myTabError == null) {
            item {
                Text(
                    text = t("home_my_empty"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        if (searching && !vm.searchBusy && vm.searchResults.isEmpty() && vm.searchError == null) {
            item {
                Text(
                    text = t("home_search_empty"),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        items(
            items = visiblePlans,
            key = { plan ->
                plan.tripPlanID?.takeIf { it.isNotBlank() }
                    ?: "${plan.username}-${plan.tripPlanName}-${plan.hashCode()}"
            },
        ) { plan ->
            PlanOverviewCard(vm, plan)
        }

        if (!searching && !recommend && !myTab && vm.plansLoadingMore) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingRow(t("home_load_more"))
                }
            }
        }

        if (!searching && !recommend && !myTab && !vm.plansHasMore && vm.plans.isNotEmpty()) {
            item {
                Text(
                    text = t("home_end"),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }

    if (showPrefecturePicker) {
        AlertDialog(
            onDismissRequest = { showPrefecturePicker = false },
            confirmButton = {
                TextButton(onClick = { showPrefecturePicker = false }) { Text(t("common_close")) }
            },
            title = { Text(t("home_prefecture_title")) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    PREFECTURES.forEach { pref ->
                        Text(
                            text = pref,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.searchPlans(pref, "PREFECTURE")
                                    showPrefecturePicker = false
                                }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }
}
