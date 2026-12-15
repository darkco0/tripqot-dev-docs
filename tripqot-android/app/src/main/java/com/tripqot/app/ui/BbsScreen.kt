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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tripqot.app.data.model.BbsChannel
import com.tripqot.app.data.model.BbsPost
import com.tripqot.app.data.model.BbsTopic

private const val AI_NAME = "TripGPT"
private const val MAX_TOPIC_LENGTH = 60
private const val ANONYMOUS_NAME = "名無しさん"

/** お知らせチャンネル。管理者のみ投稿可能(Web版 Constant.ts の cnlAnnounce と同じ) */
private const val CNL_ANNOUNCE = "announce"

/** 掲示板画像の公開 S3 バケット(Web版 NEXT_PUBLIC_BBS_FILE_URL と同じ) */
private const val BBS_FILE_URL = "https://tqmaterial-net.s3.ap-northeast-1.amazonaws.com/bbs/"

/**
 * Web版 components/utils.tsx の formatDateMdhs と同じ形式で日時を整形する。
 * 同年は "mon/d h:min"、跨年は "y/mon/d h:min"。
 */
private fun formatDateMdhs(datestr: String?): String {
    if (datestr.isNullOrBlank()) return ""
    val dt = try {
        java.time.Instant.parse(datestr).atZone(java.time.ZoneId.systemDefault())
    } catch (_: Exception) {
        return ""
    }
    val now = java.time.ZonedDateTime.now()
    val prefix = if (dt.year == now.year) "" else "${dt.year}/"
    return "$prefix${dt.monthValue}/${dt.dayOfMonth} ${dt.hour}:%02d".format(dt.minute)
}

/** 直近1週間以内に更新されたかどうか(チャンネルの高亮表示に使う) */
private fun isUpdatedWithinAWeek(datestr: String?): Boolean {
    if (datestr.isNullOrBlank()) return false
    val dt = try {
        java.time.Instant.parse(datestr)
    } catch (_: Exception) {
        return false
    }
    return dt.isAfter(java.time.Instant.now().minus(java.time.Duration.ofDays(7)))
}

/** 本文中の画像プレースホルダ (img://filename) を実際の S3 URL に置換する(Web版 markdown.tsx と同じ)。 */
private fun resolveBbsImages(content: String?, postId: String?): String? {
    if (content == null) return null
    val pid = postId?.takeIf { it.isNotBlank() } ?: return content
    return content.replace(Regex("""\(img://([^)]*)\)""")) { m ->
        "($BBS_FILE_URL$pid/${m.groupValues[1]})"
    }
}

/** Web版 getBbsChannelName と同じく指定言語の名称を返す */
private fun channelName(channel: BbsChannel): String {
    val langs = channel.channelName ?: emptyList()
    val value = langs.firstOrNull { it.language == "ja" }?.value
        ?: langs.firstOrNull()?.value
        ?: channel.channelId
        ?: ""
    return value.replace("{{ai}}", AI_NAME)
}

// ------------------------------------------------------------------ 掲示板トップ

@Composable
fun BbsHomeScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadBbsHome() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると最新の状態に更新する
            .pullToRefresh(vm.bbsBusy) { vm.loadBbsHome() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "掲示板",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        item {
            Text(
                text = "tripqot の掲示板です。AI への相談もここから行えます。",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (vm.bbsBusy) item { LoadingRow("掲示板を読み込み中…") }
        vm.bbsError?.let { item { ErrorText(it) } }

        if (!vm.bbsBusy && vm.bbsTopChannels.isEmpty()) {
            item { Text("チャンネルがありません。", style = MaterialTheme.typography.bodySmall) }
        }

        vm.bbsTopChannels.forEach { top ->
            item {
                Text(
                    text = channelName(top.channel),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (top.children.isEmpty()) {
                item { ChannelRow(vm, top.channel) }
            } else {
                items(top.children) { child ->
                    ChannelRow(vm, child)
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(vm: AppViewModel, channel: BbsChannel) {
    val id = channel.channelId ?: return
    // 直近1週間で更新があったチャンネルは高亮(淡い赤背景 + 赤丸)で目立たせる
    val recent = isUpdatedWithinAWeek(channel.lastPostedOn)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                vm.navigate(AppRoute.BbsChannel(id, channelName(channel)))
            },
        colors = if (recent) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (recent) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
            }
            Text(
                text = channelName(channel),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            // Web版 channel-row.tsx と同じく最終更新日時を表示する
            formatDateMdhs(channel.lastPostedOn).takeIf { it.isNotBlank() }?.let { date ->
                Text(
                    text = date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(
                text = "${channel.topicCount ?: 0} トピック",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

// ------------------------------------------------------------------ チャンネル

@Composable
fun BbsChannelScreen(vm: AppViewModel, route: AppRoute.BbsChannel) {
    LaunchedEffect(route) {
        vm.loadChannelTopics(route.channelId)
        vm.loadBbsChildChannels(route.channelId)
    }
    // 新規トピックをリアルタイム購読し、画面離脱時に解除する
    DisposableEffect(route.channelId) {
        vm.subscribeChannelTopics(route.channelId)
        onDispose { vm.stopChannelTopicsSubscription() }
    }
    var showCreate by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張るとトピック一覧を最新の状態に更新する
            .pullToRefresh(vm.bbsTopicsBusy) { vm.loadChannelTopics(route.channelId) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // パンくずリスト(Web版の breadcrumb 相当)
        item {
            Text(
                text = "掲示板 › ${route.channelName}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Text(
                text = route.channelName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        // 子チャンネル一覧
        if (vm.bbsChildChannels.isNotEmpty()) {
            item { Text("サブチャンネル", style = MaterialTheme.typography.labelMedium) }
            items(vm.bbsChildChannels) { child ->
                ChannelRow(vm, child)
            }
            item { HorizontalDivider() }
        }

        item {
            // お知らせチャンネルは管理者のみ投稿可能(Web版 canCreateTopic と同じ)
            val canCreate =
                vm.username != null && (route.channelId != CNL_ANNOUNCE || vm.isAdmin())
            Button(
                onClick = { showCreate = true },
                enabled = canCreate,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("新しいトピック")
            }
            if (!canCreate) {
                Text(
                    text = if (vm.username == null) {
                        "投稿するにはログインしてください。"
                    } else {
                        "お知らせは管理者のみ投稿できます。"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        if (vm.bbsTopicsBusy) item { LoadingRow("トピックを読み込み中…") }
        vm.bbsTopicsError?.let { item { ErrorText(it) } }
        vm.bbsPostMessage?.let { item { Text(it, style = MaterialTheme.typography.bodySmall) } }

        if (!vm.bbsTopicsBusy && vm.bbsTopics.isEmpty()) {
            item { Text("トピックがありません。", style = MaterialTheme.typography.bodySmall) }
        }

        items(vm.bbsTopics.filterNot { vm.isBlocked(it.ownername) }) { topic ->
            TopicRow(vm, route.channelId, topic)
        }
    }

    if (showCreate) {
        CreateTopicDialog(
            onDismiss = { showCreate = false },
            onCreate = { title, content, askAI, anonymous ->
                vm.createBbsTopic(route.channelId, title, content, askAI, anonymous)
                showCreate = false
            },
        )
    }
}

@Composable
private fun TopicRow(vm: AppViewModel, channelId: String, topic: BbsTopic) {
    val ownername = topic.ownername ?: return
    val topicId = topic.topicId ?: return
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                vm.navigate(
                    AppRoute.BbsTopic(
                        channelId = channelId,
                        ownername = ownername,
                        topicId = topicId,
                        topicTitle = topic.topic ?: "",
                    ),
                )
            },
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (topic.pinTop == true) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "ピン留め",
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }
                Text(
                    text = topic.topic ?: "(無題)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Web版 topic-row.tsx と同じく最終更新日時を表示する(作者名ではない)
                formatDateMdhs(topic.lastPostedOn).takeIf { it.isNotBlank() }?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                Text(
                    text = "${topic.postCount ?: 0} 投稿",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun CreateTopicDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, Boolean, Boolean) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var askAI by remember { mutableStateOf(true) }
    var anonymous by remember { mutableStateOf(false) }
    val titleError = title.length > MAX_TOPIC_LENGTH

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onCreate(title.trim(), content, askAI, anonymous) },
                enabled = title.isNotBlank() && !titleError && content.isNotBlank(),
            ) { Text("作成") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
        title = { Text("新しいトピック") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("タイトル（${MAX_TOPIC_LENGTH}文字以内）") },
                    isError = titleError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("本文（Markdown 可）") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("AI に回答させる", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = askAI, onCheckedChange = { askAI = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("匿名で投稿", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = anonymous, onCheckedChange = { anonymous = it })
                }
            }
        },
    )
}

// ------------------------------------------------------------------ トピック

@Composable
fun BbsTopicScreen(vm: AppViewModel, route: AppRoute.BbsTopic) {
    LaunchedEffect(route) { vm.loadTopicPosts(route.ownername, route.topicId) }
    // 新規投稿をリアルタイム購読し、画面離脱時に解除する
    DisposableEffect(route.topicId) {
        vm.subscribeTopicPosts(route.topicId)
        onDispose { vm.stopTopicPostsSubscription() }
    }
    var reply by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<BbsPost?>(null) }
    var anonymous by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BbsPost?>(null) }
    var editText by remember { mutableStateOf("") }
    var reportTarget by remember { mutableStateOf<ReportTarget?>(null) }
    var blockTarget by remember { mutableStateOf<Pair<String, String?>?>(null) }

    reportTarget?.let { t -> ReportDialog(vm = vm, target = t, onDismiss = { reportTarget = null }) }
    blockTarget?.let { (u, label) ->
        BlockUserDialog(vm = vm, username = u, label = label, onDismiss = { blockTarget = null })
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            // 先頭で下に引っ張ると投稿を最新の状態に更新する
            .pullToRefresh(vm.bbsPostsBusy) { vm.loadTopicPosts(route.ownername, route.topicId) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = "掲示板 › ${route.channelId}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Text(
                text = route.topicTitle.ifBlank { "トピック" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }

        if (vm.bbsPostsBusy) item { LoadingRow("投稿を読み込み中…") }
        vm.bbsPostsError?.let { item { ErrorText(it) } }

        items(vm.visiblePosts(vm.bbsPosts)) { post ->
            PostCard(
                post = post,
                isMine = vm.username != null && post.username == vm.username,
                canBlock = vm.canModerateUser(post.username),
                onReply = {
                    replyTo = post
                    reply = ""
                },
                onEdit = {
                    editing = post
                    editText = post.content ?: ""
                },
                onDelete = { post.postId?.let { vm.deleteBbsPost(route.ownername, route.topicId, it) } },
                onReport = {
                    reportTarget = ReportTarget(
                        kind = ReportKind.BBS_POST,
                        title = route.topicTitle.ifBlank { "トピック" },
                        ownerUsername = post.username,
                        ownerLabel = post.displayName,
                        postId = post.postId,
                        topicId = route.topicId,
                        excerpt = post.content,
                    )
                },
                onBlock = { post.username?.let { blockTarget = it to post.displayName } },
            )
        }

        item {
            if (replyTo != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${replyTo?.displayName?.takeIf { it.isNotBlank() } ?: replyTo?.username ?: ""} への返信",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    TextButton(onClick = { replyTo = null }) { Text("解除") }
                }
            }
            OutlinedTextField(
                value = reply,
                onValueChange = { reply = it },
                label = { Text(if (replyTo == null) "返信を入力（Markdown 可）" else "返信を入力") },
                minLines = 3,
                enabled = vm.username != null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("匿名で投稿", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = anonymous, onCheckedChange = { anonymous = it })
            }
        }
        item {
            Button(
                onClick = {
                    val target = replyTo
                    if (target != null) {
                        target.postId?.let {
                            vm.replyBbsPost(route.ownername, route.topicId, it, reply, anonymous)
                        }
                    } else {
                        vm.replyBbsTopic(route.ownername, route.topicId, route.channelId, reply, anonymous)
                    }
                    reply = ""
                    replyTo = null
                },
                enabled = vm.username != null && reply.isNotBlank() && !vm.bbsPostBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (vm.bbsPostBusy) "送信中…" else "返信する")
            }
        }
        if (vm.username == null) {
            item {
                Text(
                    "返信するにはログインしてください。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        vm.bbsPostMessage?.let {
            item { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }

    val target = editing
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editing = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        target.postId?.let { vm.updateBbsPost(route.ownername, route.topicId, it, editText) }
                        editing = null
                    },
                    enabled = editText.isNotBlank() && !vm.bbsPostBusy,
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("キャンセル") } },
            title = { Text("投稿を編集") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
        )
    }
}

@Composable
private fun PostCard(
    post: BbsPost,
    isMine: Boolean,
    canBlock: Boolean,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val author = post.displayName?.takeIf { it.isNotBlank() }
        ?: post.username
        ?: ANONYMOUS_NAME

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = author,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (post.postId != null) {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "メニュー")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("返信") },
                            onClick = { menu = false; onReply() },
                        )
                        if (isMine) {
                            DropdownMenuItem(
                                text = { Text("編集") },
                                onClick = { menu = false; onEdit() },
                            )
                            DropdownMenuItem(
                                text = { Text("削除") },
                                onClick = { menu = false; onDelete() },
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("通報") },
                                onClick = { menu = false; onReport() },
                            )
                            if (canBlock) {
                                DropdownMenuItem(
                                    text = { Text("このユーザーをブロック") },
                                    onClick = { menu = false; onBlock() },
                                )
                            }
                        }
                    }
                }
            }
            MarkdownText(
                text = resolveBbsImages(post.content, post.postId),
                onLinkClick = { openUrl(context, it) },
            )
            Text(
                text = post.createdOn ?: "",
                style = MaterialTheme.typography.labelSmall,
            )
            if (post.replyPostId != null) {
                Text(
                    text = "（返信）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
        }
    }
}
