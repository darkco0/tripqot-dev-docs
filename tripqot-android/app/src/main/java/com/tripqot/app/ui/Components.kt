package com.tripqot.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

/** 外部 URL を既定のブラウザ等で開く(実機では Google マップ等のアプリが起動する)。 */
fun openUrl(context: android.content.Context, url: String) {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** 文字列中に現れる URL を検出する(末尾の句読点・括弧を含めない)。 */
private val URL_REGEX = Regex("""https?://[^\s<>"'）)】\]]+""")

/**
 * 本文中の URL を自動検出してタップ可能なリンクとして描画する。
 * Web版の紹介文・地点メモ・住所など、外部リンクを含む可能性のある本文に使う。
 */
@Composable
fun LinkifiedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    val baseColor = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color
    val annotated = remember(text, baseColor, linkColor) {
        buildAnnotatedString {
            var last = 0
            URL_REGEX.findAll(text).forEach { m ->
                if (m.range.first > last) append(text.substring(last, m.range.first))
                val url = m.value
                pushStringAnnotation(tag = "url", annotation = url)
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append(url)
                }
                pop()
                last = m.range.last + 1
            }
            if (last < text.length) append(text.substring(last))
        }
    }
    ClickableText(
        text = annotated,
        modifier = modifier,
        style = style.copy(color = baseColor),
        onClick = { offset ->
            annotated.getStringAnnotations(tag = "url", start = offset, end = offset)
                .firstOrNull()?.let { openUrl(context, it.item) }
        },
    )
}

/** Web版ようなS3(protected)画像の表示。key はバケット内のキー。 */
@Composable
fun S3Image(
    vm: AppViewModel,
    key: String?,
    identityID: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    background: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val url by produceState<String?>(initialValue = null, key, identityID) {
        value = if (!key.isNullOrBlank()) vm.imageUrl(key, identityID) else null
    }
    Box(
        modifier = modifier.background(background),
        contentAlignment = Alignment.Center,
    ) {
        when {
            key.isNullOrBlank() -> Text(t("common_image_none"), style = MaterialTheme.typography.labelSmall)
            url != null -> AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
            else -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
    }
}

/** 旅程サムネイル(16:9) + 右下に旅費を重ねる */
@Composable
fun TripPlanThumbnail(
    vm: AppViewModel,
    planId: String?,
    thumbnailId: String?,
    identityID: String?,
    expenses: Int?,
    expensesUnit: String?,
    contentDescription: String?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
        contentAlignment = Alignment.Center,
    ) {
        S3Image(
            vm = vm,
            key = if (!planId.isNullOrBlank() && !thumbnailId.isNullOrBlank()) "$planId/$thumbnailId" else null,
            identityID = identityID,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
        )
        if (expenses != null && expenses > 0) {
            val unit = expensesUnit ?: ""
            val prefix = if (expenses == 5000) "～" else ""
            val suffix = if (expenses == 100000) "～" else ""
            Text(
                text = t("expenses_per_person", "$prefix$unit${"%,d".format(expenses)}$suffix"),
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

@Composable
fun LoadingRow(text: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp))
        Text(text ?: t("common_loading"), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ErrorText(message: String?) {
    if (message.isNullOrBlank()) return
    Text(
        text = message,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** 旅程カード(タイムライン/検索結果/いいね一覧などで共通) */
@Composable
fun PlanOverviewCard(vm: AppViewModel, plan: com.tripqot.app.data.model.TripPlanOverview) {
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
                text = plan.tripPlanName ?: t("common_untitled_trip"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            Text(
                text = t(
                    "plan_by",
                    plan.displayName?.takeIf { it.isNotBlank() }
                        ?: plan.username?.takeIf { it.isNotBlank() }
                        ?: t("plan_unknown"),
                ),
                style = MaterialTheme.typography.labelSmall,
            )
            val tags = plan.tripPlanTags?.joinToString(" ") { "#" + com.tripqot.app.data.CountryNames.displayForTag(it) }
            if (!tags.isNullOrBlank()) {
                Text(text = tags, style = MaterialTheme.typography.labelSmall)
            }
            plan.description?.takeIf { it.isNotBlank() }?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = t("plan_stats", plan.likedCount ?: 0, plan.quotedCount ?: 0, plan.views ?: 0),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Web版 Constant.ts の transportationIcons に対応する日本語ラベル */
val transportationLabels: Map<String, String> = mapOf(
    "walk" to "徒歩",
    "train" to "電車",
    "bus" to "バス",
    "bicycle" to "自転車",
    "motorcycle" to "バイク",
    "car" to "車",
    "airplane" to "飛行機",
    "ship" to "船",
    "ropeway" to "ロープウェイ",
)

fun transportationLabel(key: String?): String =
    if (key.isNullOrBlank()) "" else transportationLabels[key] ?: key

/** 交通手段のラベル。現在の言語で翻訳して返す(未定義は日本語ラベルへフォールバック)。 */
@Composable
fun transportationLabelLocalized(key: String?): String {
    if (key.isNullOrBlank()) return ""
    val i18nKey = "transport_$key"
    val translated = t(i18nKey)
    return if (translated == i18nKey) (transportationLabels[key] ?: key) else translated
}

/** ISO(YYYY-MM-DD) -> DatePicker が使う UTC 深夜のミリ秒 */
private fun isoDateToUtcMillis(iso: String): Long? =
    try {
        java.time.LocalDate.parse(iso.trim())
            .atStartOfDay(java.time.ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    } catch (_: Exception) {
        null
    }

/** UTC ミリ秒 -> ISO(YYYY-MM-DD) */
private fun utcMillisToIsoDate(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis)
        .atZone(java.time.ZoneOffset.UTC)
        .toLocalDate()
        .toString()

/**
 * 日付入力欄。テキスト入力ではなく Material3 のカレンダー(DatePicker)を開いて選択する。
 * 値は "YYYY-MM-DD" 形式。既存値が無い場合は今日を初期選択にする。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.DateRange, contentDescription = t("common_calendar")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = enabled) { showPicker = true },
        )
    }

    if (showPicker) {
        val initialMillis = isoDateToUtcMillis(value)
            ?: isoDateToUtcMillis(java.time.LocalDate.now().toString())
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onValueChange(utcMillisToIsoDate(it)) }
                    showPicker = false
                }) { Text(t("common_ok")) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(t("common_cancel")) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/**
 * 時刻入力欄。テキスト入力ではなく Material3 のタイムピッカーを開いて選択する。
 * 値は "HH:mm" 形式。既存値が無い場合は 09:00 を初期選択にする。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.Schedule, contentDescription = t("common_time")) },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = enabled) { showPicker = true },
        )
    }

    if (showPicker) {
        val parts = value.split(":")
        val pickerState = rememberTimePickerState(
            initialHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 9,
            initialMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onValueChange("%02d:%02d".format(pickerState.hour, pickerState.minute))
                    showPicker = false
                }) { Text(t("common_ok")) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(t("common_cancel")) }
            },
            title = { Text(label) },
            text = { TimePicker(state = pickerState) },
        )
    }
}

/**
 * 地点のサムネイル(16:9)。Web版 spot-thumbnail.tsx と同じく右下に
 * 拡大アイコン + 「N枚」を重ね、タップで拡大表示する。
 */
@Composable
fun SpotThumbnail(
    vm: AppViewModel,
    planId: String?,
    identityID: String?,
    name: String?,
    thumbnailID: String?,
    photoIDs: List<String>?,
    onClick: () -> Unit,
) {
    val count = photoIDs?.size?.takeIf { it > 0 } ?: if (!thumbnailID.isNullOrBlank()) 1 else 0
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clickable(enabled = count > 0, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        S3Image(
            vm = vm,
            key = if (!planId.isNullOrBlank() && !thumbnailID.isNullOrBlank()) "$planId/$thumbnailID" else null,
            identityID = identityID,
            contentDescription = name,
            modifier = Modifier.fillMaxSize(),
        )
        if (count > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.ZoomIn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(4.dp))
                Text(
                    text = t("photos_count", count),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/**
 * 写真の拡大表示。画像は画面高の約 60%、左右スワイプと「前へ/次へ」で切替。
 * ダブルタップまたはピンチ(2本指)でズーム。ズーム中はパン可能。
 * 等倍時は 1 本指スワイプを消費せず、ページャの左右スワイプを妨げない。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EnlargePhotoDialog(
    vm: AppViewModel,
    planId: String?,
    identityID: String?,
    photoIDs: List<String>,
    title: String?,
    initialIndex: Int = 0,
    onDismiss: () -> Unit,
) {
    if (photoIDs.isEmpty()) return
    val startIndex = initialIndex.coerceIn(0, photoIDs.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = startIndex,
        pageCount = { photoIDs.size },
    )
    var pageZoomed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) { pageZoomed = false }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = !pageZoomed && photoIDs.size > 1,
                ) { page ->
                    val photoId = photoIDs[page]
                    var scale by remember(photoId) { mutableFloatStateOf(1f) }
                    var offsetX by remember(photoId) { mutableFloatStateOf(0f) }
                    var offsetY by remember(photoId) { mutableFloatStateOf(0f) }

                    LaunchedEffect(scale) {
                        if (page == pagerState.currentPage) {
                            pageZoomed = scale > 1.01f
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val imageModifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.6f)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            )
                            // ダブルタップで拡大/等倍に切り替える。
                            .pointerInput(photoId) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.01f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 2.5f
                                        }
                                    },
                                )
                            }
                            // ピンチ(2本指)は常時有効。1本指のパンはズーム中のみ消費し、
                            // 等倍時はページャの左右スワイプを妨げない。
                            .pointerInput(photoId) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pointerCount = event.changes.count { it.pressed }
                                        if (pointerCount >= 2 || scale > 1.01f) {
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            val newScale = (scale * zoomChange).coerceIn(1f, 6f)
                                            if (newScale <= 1.01f) {
                                                scale = 1f
                                                offsetX = 0f
                                                offsetY = 0f
                                            } else {
                                                scale = newScale
                                                offsetX += panChange.x
                                                offsetY += panChange.y
                                            }
                                            event.changes.forEach {
                                                if (it.positionChanged()) it.consume()
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                        S3Image(
                            vm = vm,
                            key = if (!planId.isNullOrBlank()) "$planId/$photoId" else null,
                            identityID = identityID,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            background = Color.Black,
                            modifier = imageModifier,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = t("common_close"),
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = buildString {
                            if (!title.isNullOrBlank()) append(title)
                            if (photoIDs.size > 1) {
                                if (isNotEmpty()) append("  ")
                                append("${pagerState.currentPage + 1} / ${photoIDs.size}")
                            }
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (photoIDs.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val prev =
                                        (pagerState.currentPage - 1 + photoIDs.size) % photoIDs.size
                                    pagerState.animateScrollToPage(prev)
                                }
                            },
                        ) {
                            Text(t("common_prev"), color = Color.White)
                        }
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val next = (pagerState.currentPage + 1) % photoIDs.size
                                    pagerState.animateScrollToPage(next)
                                }
                            },
                        ) {
                            Text(t("common_next"), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 一覧(LazyColumn など)の Modifier に付けるだけで使えるプル・トゥ・リフレッシュ。
 *
 * 一覧の先頭でさらに下に引っ張ると [onRefresh] を実行し、[refreshing] が false になるまで
 * 画面上部にインジケータを表示する。material3 1.2.x には PullToRefresh が無いため
 * NestedScroll と描画フェーズで自前実装している。
 * 引っ張って更新した場合のみインジケータを出すので、画面表示時の自動読み込み
 * ([refreshing] が単に true)では表示されない。
 *
 * ```
 * LazyColumn(
 *     modifier = Modifier.fillMaxSize().pullToRefresh(vm.plansBusy) { vm.refreshHome() },
 * ) { ... }
 * ```
 */
@Composable
fun Modifier.pullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
): Modifier {
    val density = LocalDensity.current
    val thresholdPx = with(density) { 72.dp.toPx() }
    val maxOffsetPx = with(density) { 140.dp.toPx() }
    val indicatorSizePx = with(density) { 36.dp.toPx() }
    val indicatorRestPx = with(density) { 48.dp.toPx() }
    val strokePx = with(density) { 3.dp.toPx() }
    val indicatorColor = MaterialTheme.colorScheme.primary

    // 引っ張り量(px)とインジケータの回転角(度)
    val offset = remember { Animatable(0f) }
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    // 引っ張って更新した時だけインジケータを表示するためのフラグ
    var pulled by remember { mutableStateOf(false) }

    LaunchedEffect(refreshing) {
        if (!refreshing) {
            pulled = false
            rotation.snapTo(0f)
            return@LaunchedEffect
        }
        // 読み込み中はインジケータを回し続ける
        while (true) {
            rotation.snapTo(0f)
            rotation.animateTo(
                targetValue = 360f,
                animationSpec = tween(durationMillis = 900, easing = LinearEasing),
            )
        }
    }

    val connection = remember(thresholdPx, maxOffsetPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 上方向へ戻すスクロールで引っ張り量を減らす
                if (available.y < 0f && offset.value > 0f) {
                    val consume = offset.value.coerceAtMost(-available.y)
                    scope.launch { offset.snapTo(offset.value - consume) }
                    return Offset(0f, -consume)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // 先頭で下方向にドラッグしている分を引っ張り量として受け取る
                if (source == NestedScrollSource.Drag && available.y > 0f) {
                    val next = (offset.value + available.y * 0.5f).coerceIn(0f, maxOffsetPx)
                    scope.launch { offset.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset.value <= 0f) return Velocity.Zero
                if (offset.value >= thresholdPx) {
                    pulled = true
                    currentOnRefresh()
                }
                offset.animateTo(0f)
                // 引っ張り中の速度は消費し、以降の慣性スクロールへは進ませない
                return available
            }
        }
    }

    return this
        .nestedScroll(connection)
        .drawWithContent {
            drawContent()
            val spinning = pulled && refreshing
            val pull = if (spinning) maxOf(offset.value, indicatorRestPx) else offset.value
            if (!spinning && pull <= 0f) return@drawWithContent
            val radius = indicatorSizePx / 2f
            val centerY = pull - radius
            val topLeft = Offset(size.width / 2f - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            if (spinning) {
                drawArc(
                    color = indicatorColor,
                    startAngle = rotation.value,
                    sweepAngle = 300f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            } else {
                // 引っ張り量に応じて弧を伸ばす
                val progress = (pull / thresholdPx).coerceIn(0f, 1f)
                drawArc(
                    color = indicatorColor.copy(alpha = progress),
                    startAngle = -90f,
                    sweepAngle = 300f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
}
