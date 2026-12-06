package com.splayer.android.remote

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.SPlayerApplication

/**
 * MCP Streamable HTTP 桥接：把播放器能力暴露为标准 tools，
 * 让桌面 AI 客户端 / 自动化脚本可以像插件一样控制 Android 播放器。
 */
object McpBridge {

    private const val PROTOCOL_VERSION = "2024-11-05"

    suspend fun handle(app: SPlayerApplication, request: JsonObject?): JsonObject {
        val id = request?.get("id")?.takeUnless { it.isJsonNull }
        val method = request?.get("method")?.asString.orEmpty()
        if (id == null) return JsonObject() // notification，无需响应体

        val result = when (method) {
            "initialize" -> JsonObject().apply {
                addProperty("protocolVersion", PROTOCOL_VERSION)
                add("capabilities", JsonObject().apply { add("tools", JsonObject()) })
                add("serverInfo", JsonObject().apply {
                    addProperty("name", "splayer-android")
                    addProperty("version", "1.0.0")
                })
            }
            "tools/list" -> JsonObject().apply { add("tools", tools()) }
            "tools/call" -> {
                val params = request?.getAsJsonObject("params")
                val name = params?.get("name")?.asString.orEmpty()
                val args = params?.getAsJsonObject("arguments") ?: JsonObject()
                toolCall(app, name, args)
            }
            "ping" -> JsonObject()
            else -> return JsonObject().apply {
                addProperty("jsonrpc", "2.0")
                add("id", id)
                add("error", JsonObject().apply {
                    addProperty("code", -32601)
                    addProperty("message", "Method not found: $method")
                })
            }
        }
        return JsonObject().apply {
            addProperty("jsonrpc", "2.0")
            add("id", id)
            add("result", result)
        }
    }

    private suspend fun toolCall(app: SPlayerApplication, name: String, args: JsonObject): JsonObject {
        val command = JsonObject().apply {
            addProperty("action", when (name) {
                "splayer_play" -> "play"
                "splayer_pause" -> "pause"
                "splayer_toggle" -> "toggle"
                "splayer_next" -> "next"
                "splayer_previous" -> "previous"
                "splayer_seek" -> "seek"
                "splayer_search" -> "search"
                "splayer_play_song" -> "play_query"
                "splayer_set_pitch" -> "set_pitch"
                "splayer_set_speed" -> "set_speed"
                "splayer_set_eq" -> "set_eq"
                "splayer_clear_queue" -> "clear_queue"
                else -> name.removePrefix("splayer_")
            })
            args.entrySet().forEach { (k, v) -> add(k, v) }
        }
        val response = CommandDispatcher.execute(app, command)
        val text = response.toString()
        return JsonObject().apply {
            add("content", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("type", "text")
                    addProperty("text", text)
                })
            })
            addProperty("isError", response.get("ok")?.asBoolean?.not() ?: false)
        }
    }

    private fun tools(): JsonArray {
        fun tool(name: String, description: String, properties: JsonObject = JsonObject(), required: JsonArray = JsonArray()) =
            JsonObject().apply {
                addProperty("name", name)
                addProperty("description", description)
                add("inputSchema", JsonObject().apply {
                    addProperty("type", "object")
                    add("properties", properties)
                    add("required", required)
                })
            }

        fun stringProp(description: String) = JsonObject().apply {
            addProperty("type", "string")
            addProperty("description", description)
        }
        fun numberProp(description: String) = JsonObject().apply {
            addProperty("type", "number")
            addProperty("description", description)
        }

        return JsonArray().apply {
            add(tool("splayer_status", "获取当前播放状态、歌名、进度、变调与变速"))
            add(tool("splayer_play", "开始播放"))
            add(tool("splayer_pause", "暂停播放"))
            add(tool("splayer_toggle", "播放/暂停切换"))
            add(tool("splayer_next", "播放下一首"))
            add(tool("splayer_previous", "播放上一首"))
            add(tool("splayer_seek", "跳转到指定播放位置（毫秒）",
                JsonObject().apply { add("position", numberProp("毫秒")) }))
            add(tool("splayer_search", "搜索网易云歌曲",
                JsonObject().apply { add("query", stringProp("关键词")) },
                JsonArray().apply { add("query") }))
            add(tool("splayer_play_song", "按关键词搜索并播放第一首歌曲",
                JsonObject().apply { add("query", stringProp("关键词")) },
                JsonArray().apply { add("query") }))
            add(tool("splayer_set_pitch", "设置变调，单位半音，支持 0.1 精度，范围 -12~12",
                JsonObject().apply { add("semitones", numberProp("半音")) },
                JsonArray().apply { add("semitones") }))
            add(tool("splayer_set_speed", "设置播放速度 0.5~2.0",
                JsonObject().apply { add("speed", numberProp("倍速")) },
                JsonArray().apply { add("speed") }))
            add(tool("splayer_set_eq", "设置 10 段 EQ 增益（dB，范围 -12~12）",
                JsonObject().apply { add("gains", JsonObject().apply {
                    addProperty("type", "array"); addProperty("description", "10 个 dB 数值")
                }) },
                JsonArray().apply { add("gains") }))
            add(tool("splayer_clear_queue", "清空播放队列"))
        }
    }
}
