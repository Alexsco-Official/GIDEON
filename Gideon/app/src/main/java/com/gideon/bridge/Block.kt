package com.gideon.bridge

import kotlinx.serialization.json.*

// ================================================================
// BLOCK COMPOSITION SYSTEM — data models (GIDEON_EVENT_SCHEMA.md §7a)
// ----------------------------------------------------------------
// One shared vocabulary of blocks, reused by any workspace built
// from here on (Research is the first). Unknown block types are
// skipped, not crashed on — same forward-compat rule as unknown
// top-level events.
// ================================================================

sealed class Block {
    data class Text(val style: String, val content: String) : Block()
    data class SourceListItem(val title: String, val url: String?, val status: String)
    data class SourceList(val label: String?, val items: List<SourceListItem>) : Block()
    data class ListBlock(val label: String?, val items: List<String>) : Block()
    data class ScheduleItem(val day: String, val label: String, val time: String?)
    data class Schedule(val label: String?, val items: List<ScheduleItem>) : Block()
    data class Variable(val name: String, val value: String)
    data class Variables(val label: String?, val items: List<Variable>) : Block()
    data class Graph(val label: String?) : Block()
    data class FileItem(val name: String, val type: String)
    data class FileList(val label: String?, val items: List<FileItem>) : Block()
    data class Progress(val label: String?, val percent: Int) : Block()
    object Divider : Block()
    data class ActionRow(val actions: List<String>) : Block()
    data class Unknown(val type: String) : Block()
}

fun parseBlocks(blocksJson: JsonElement?): List<Block> {
    val arr = blocksJson as? JsonArray ?: return emptyList()
    return arr.mapNotNull { el ->
        val obj = el as? JsonObject ?: return@mapNotNull null
        when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "text" -> Block.Text(
                style = obj["style"]?.jsonPrimitive?.contentOrNull ?: "body",
                content = obj["content"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            )
            "source_list" -> Block.SourceList(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                items = obj["items"]?.jsonArray?.mapNotNull { item ->
                    val io = item as? JsonObject ?: return@mapNotNull null
                    Block.SourceListItem(
                        title = io["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        url = io["url"]?.jsonPrimitive?.contentOrNull,
                        status = io["status"]?.jsonPrimitive?.contentOrNull ?: "pending"
                    )
                } ?: emptyList()
            )
            "list" -> Block.ListBlock(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                items = obj["items"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            )
            "schedule" -> Block.Schedule(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                items = obj["items"]?.jsonArray?.mapNotNull { item ->
                    val io = item as? JsonObject ?: return@mapNotNull null
                    Block.ScheduleItem(
                        day = io["day"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        label = io["label"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        time = io["time"]?.jsonPrimitive?.contentOrNull
                    )
                } ?: emptyList()
            )
            "progress" -> Block.Progress(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                percent = obj["percent"]?.jsonPrimitive?.intOrNull ?: 0
            )
            "variables" -> Block.Variables(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                items = obj["items"]?.jsonArray?.mapNotNull { item ->
                    val io = item as? JsonObject ?: return@mapNotNull null
                    Block.Variable(
                        name = io["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        value = io["value"]?.jsonPrimitive?.contentOrNull ?: ""
                    )
                } ?: emptyList()
            )
            "graph" -> Block.Graph(label = obj["label"]?.jsonPrimitive?.contentOrNull)
            "file_list" -> Block.FileList(
                label = obj["label"]?.jsonPrimitive?.contentOrNull,
                items = obj["items"]?.jsonArray?.mapNotNull { item ->
                    val io = item as? JsonObject ?: return@mapNotNull null
                    Block.FileItem(
                        name = io["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        type = io["type"]?.jsonPrimitive?.contentOrNull ?: "file"
                    )
                } ?: emptyList()
            )
            "divider" -> Block.Divider
            "action_row" -> Block.ActionRow(
                actions = obj["actions"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            )
            else -> Block.Unknown(obj["type"]?.jsonPrimitive?.contentOrNull ?: "?")
        }
    }
}
