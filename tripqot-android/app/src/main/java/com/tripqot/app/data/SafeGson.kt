package com.tripqot.app.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type

/**
 * 端末キャッシュ用 Gson。
 * JSON の数値が Double で来ても Int / Int? に落とせるようにし、
 * キャッシュ復元時の ClassCast / NumberFormat クラッシュを防ぐ。
 */
object SafeGson {
    /** プリミティブ int 用(null は 0。unbox NPE 防止) */
    private val primitiveIntAdapter = object : JsonDeserializer<Int>, JsonSerializer<Int> {
        override fun deserialize(
            json: JsonElement?,
            typeOfT: Type?,
            context: JsonDeserializationContext?,
        ): Int {
            if (json == null || json.isJsonNull) return 0
            val p = runCatching { json.asJsonPrimitive }.getOrNull() ?: return 0
            return when {
                p.isNumber -> p.asDouble.toInt()
                p.isString -> p.asString.toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }
        }

        override fun serialize(
            src: Int?,
            typeOfSrc: Type?,
            context: JsonSerializationContext?,
        ): JsonElement = JsonPrimitive(src ?: 0)
    }

    /** 参照 Integer / Int? 用(null はそのまま null) */
    private val boxedIntAdapter = object : JsonDeserializer<Int?>, JsonSerializer<Int?> {
        override fun deserialize(
            json: JsonElement?,
            typeOfT: Type?,
            context: JsonDeserializationContext?,
        ): Int? {
            if (json == null || json.isJsonNull) return null
            val p = runCatching { json.asJsonPrimitive }.getOrNull() ?: return null
            return when {
                p.isNumber -> p.asDouble.toInt()
                p.isString -> p.asString.toDoubleOrNull()?.toInt()
                else -> null
            }
        }

        override fun serialize(
            src: Int?,
            typeOfSrc: Type?,
            context: JsonSerializationContext?,
        ): JsonElement {
            if (src == null) return com.google.gson.JsonNull.INSTANCE
            return JsonPrimitive(src)
        }
    }

    val instance: Gson = GsonBuilder()
        .registerTypeAdapter(Int::class.javaPrimitiveType, primitiveIntAdapter)
        .registerTypeAdapter(Int::class.javaObjectType, boxedIntAdapter)
        .create()
}
