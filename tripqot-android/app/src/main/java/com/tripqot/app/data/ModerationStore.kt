package com.tripqot.app.data

import android.content.Context
import com.google.gson.reflect.TypeToken

/**
 * ブロック中ユーザーと「通報して非表示にした投稿」を端末内に保存する(App Store ガイドライン 1.2 対応)。
 *
 * バックエンドにブロック用 API が無いため端末ローカルで管理する。
 * - blockedUsers: username → 表示名(設定画面の一覧表示用)
 * - hiddenContent: 通報済みで非表示にしたコンテンツのキー(`plan:<owner>/<id>` / `post:<postId>`)
 */
object ModerationStore {
    private const val PREFS = "tripqot_moderation"
    private const val KEY_BLOCKED = "blocked_users_v1"
    private const val KEY_HIDDEN = "hidden_content_v1"

    private val gson = SafeGson.instance
    private val mapType = object : TypeToken<Map<String, String>>() {}.type
    private val listType = object : TypeToken<List<String>>() {}.type

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun loadBlockedUsers(context: Context): Map<String, String> = runCatching {
        val raw = prefs(context).getString(KEY_BLOCKED, null) ?: return emptyMap()
        gson.fromJson<Map<String, String>>(raw, mapType) ?: emptyMap()
    }.getOrDefault(emptyMap())

    fun saveBlockedUsers(context: Context, users: Map<String, String>) {
        prefs(context).edit().putString(KEY_BLOCKED, gson.toJson(users)).apply()
    }

    fun loadHiddenContent(context: Context): Set<String> = runCatching {
        val raw = prefs(context).getString(KEY_HIDDEN, null) ?: return emptySet()
        (gson.fromJson<List<String>>(raw, listType) ?: emptyList()).toSet()
    }.getOrDefault(emptySet())

    fun saveHiddenContent(context: Context, keys: Set<String>) {
        prefs(context).edit().putString(KEY_HIDDEN, gson.toJson(keys.toList())).apply()
    }

    fun planKey(owner: String?, planId: String?): String = "plan:${owner.orEmpty()}/${planId.orEmpty()}"

    fun postKey(postId: String?): String = "post:${postId.orEmpty()}"
}
