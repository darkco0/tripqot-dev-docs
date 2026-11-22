package com.tripqot.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** Web版 Constant.ts の PREFECTURES と同じ都道府県リスト(検索用) */
private val PREFECTURES = listOf(
    "道北(北海道)", "道東(北海道)", "道央(北海道)", "道南(北海道)",
    "青森県", "岩手県", "宮城県", "秋田県", "山形県", "福島県",
    "茨城県", "栃木県", "群馬県", "埼玉県", "千葉県", "東京都", "神奈川県",
    "新潟県", "富山県", "石川県", "福井県", "山梨県", "長野県",
    "岐阜県", "静岡県", "愛知県", "三重県",
    "滋賀県", "京都府", "大阪府", "兵庫県", "奈良県", "和歌山県",
    "鳥取県", "島根県", "岡山県", "広島県", "山口県",
    "徳島県", "香川県", "愛媛県", "高知県",
    "福岡県", "佐賀県", "長崎県", "熊本県", "大分県", "宮崎県", "鹿児島県", "沖縄県",
)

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
    var showPrefecturePicker by remember { mutableStateOf(false) }

    // 検索状態が外部(タブ切替等)で変わったら入力欄も同期する
    LaunchedEffect(vm.searchQuery) { queryInput = vm.searchQuery }

    LaunchedEffect(Unit) { vm.loadPublishedCountries() }

    val searching = vm.searchQuery.isNotBlank()
    val recommend = vm.plansOrderBy == "recommend"
    val myTab = vm.plansOrderBy == "my"

    // スクロール位置を保存する(戻ってきた時に同じ位置へ復元するため)
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> vm.saveHomeScroll(index, offset) }
    }

    // マイ旅程タブに入ったら自分の旅程を読み込む(Web版 index.tsx の myPlans)
    LaunchedEffect(myTab, vm.username) {
        if (myTab && vm.username != null) vm.loadMyTabPlans()
    }

    // 下端付近まで到達したら次ページを読み込む(無限スクロール)
    LaunchedEffect(listState, searching, recommend, myTab) {
        if (searching || recommend || myTab) return@LaunchedEffect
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

    val visiblePlans = when {
        searching -> vm.searchResults
        recommend -> vm.recommendPlans
        myTab -> vm.myTabPlans
        else -> vm.plans
    }
    val errorText = when {
        searching -> vm.searchError
        recommend -> vm.recommendError
        myTab -> vm.myTabError
        else -> vm.plansError?.takeIf { vm.plans.isEmpty() }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        item { EtcServiceBanner() }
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
                        label = { Text("マイ旅程") },
                    )
                }
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "firstPublishedOn",
                    onClick = { vm.setPlansOrder("firstPublishedOn") },
                    label = { Text("新着") },
                )
                FilterChip(
                    selected = recommend,
                    onClick = { vm.setPlansOrder("recommend"); vm.loadRecommendPlans() },
                    label = { Text("おすすめ") },
                )
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "likedCount",
                    onClick = { vm.setPlansOrder("likedCount") },
                    label = { Text("いいね順") },
                )
                FilterChip(
                    selected = !recommend && !myTab && vm.plansOrderBy == "quotedCount",
                    onClick = { vm.setPlansOrder("quotedCount") },
                    label = { Text("引用順") },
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
                    label = { Text("キーワード") },
                )
                FilterChip(
                    selected = searchType == "TAG",
                    onClick = { searchType = "TAG" },
                    label = { Text("タグ") },
                )
                TextButton(onClick = { showPrefecturePicker = true }) { Text("都道府県") }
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

        // ---- 国(ハッシュタグ)で探す ----
        if (vm.publishedCountries.isNotEmpty()) {
            item {
                Text("国から探す", style = MaterialTheme.typography.labelMedium)
            }
            items(vm.publishedCountries.chunked(4)) { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    row.forEach { country ->
                        AssistChip(
                            onClick = { vm.searchPlans(country, "TAG") },
                            label = { Text("#$country") },
                        )
                    }
                }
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
        } else if (recommend && vm.recommendBusy) {
            item { LoadingRow("おすすめを読み込み中…") }
        } else if (myTab && vm.myTabBusy && vm.myTabPlans.isEmpty()) {
            item { LoadingRow("マイ旅程を読み込み中…") }
        } else if (!searching && !recommend && !myTab && vm.plansBusy && vm.plans.isEmpty()) {
            item { LoadingRow("読み込み中…") }
        }

        if (myTab && !vm.myTabBusy && vm.myTabPlans.isEmpty() && vm.myTabError == null) {
            item {
                Text(
                    text = "作成した旅程がまだありません。",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(8.dp),
                )
            }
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
                    LoadingRow("さらに読み込み中…")
                }
            }
        }

        if (!searching && !recommend && !myTab && !vm.plansHasMore && vm.plans.isNotEmpty()) {
            item {
                Text(
                    text = "すべての旅程を表示しました。",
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
                TextButton(onClick = { showPrefecturePicker = false }) { Text("閉じる") }
            },
            title = { Text("都道府県で探す") },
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

private const val KEY_HIDE_ETC_SERVICE = "hideEtcService"
private const val ETC_PR_URL_1 = "https://prtimes.jp/main/html/rd/p/000000005.000096331.html"
private const val ETC_PR_URL_2 = "https://prtimes.jp/main/html/rd/p/000000006.000096331.html"

/** Web版 etc-service.tsx 相当のPRバナー(閉じると7日間非表示) */
@Composable
private fun EtcServiceBanner() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tripqot_prefs", Context.MODE_PRIVATE) }
    var hidden by remember {
        mutableStateOf(prefs.getLong(KEY_HIDE_ETC_SERVICE, 0L) > System.currentTimeMillis())
    }

    if (hidden) return

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "PR",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    // Web版と同じく7日間非表示にする(cookie hideEtcService max-age=604800)
                    val expire = System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000
                    prefs.edit().putLong(KEY_HIDE_ETC_SERVICE, expire).apply()
                    hidden = true
                }) {
                    Icon(Icons.Filled.Close, contentDescription = "閉じる")
                }
            }
            EtcServiceLink(context, "外構リフォームAI見積「エクステア」", ETC_PR_URL_1)
            EtcServiceLink(context, "新人弁護士向けOJT「LexMentor」", ETC_PR_URL_2)
        }
    }
}

@Composable
private fun EtcServiceLink(context: Context, title: String, url: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
            .padding(vertical = 6.dp),
    )
}
