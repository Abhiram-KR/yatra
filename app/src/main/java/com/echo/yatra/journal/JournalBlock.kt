package com.echo.yatra.journal

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** Types of content blocks in a journal entry */
enum class BlockType { TEXT, IMAGE, CHECKBOX, STICKER, LOCATION }

/** A single block of content in the journal */
data class JournalBlock(
    val type: BlockType = BlockType.TEXT,
    // TEXT
    var text: String = "",
    var bold: Boolean = false,
    var italic: Boolean = false,
    var underline: Boolean = false,
    var linkUrl: String = "",          // non-empty → hyperlink
    // IMAGE
    var imageUri: String = "",
    // CHECKBOX
    var checked: Boolean = false,
    // STICKER
    var stickerEmoji: String = "",
    // LOCATION
    var locationName: String = "",
    var locationAddress: String = "",
    var locationLat: Double = 0.0,
    var locationLng: Double = 0.0
) {
    companion object {
        fun text(t: String = "") = JournalBlock(type = BlockType.TEXT, text = t)
        fun image(uri: String)   = JournalBlock(type = BlockType.IMAGE, imageUri = uri)
        fun checkbox(t: String)  = JournalBlock(type = BlockType.CHECKBOX, text = t)
        fun sticker(emoji: String) = JournalBlock(type = BlockType.STICKER, stickerEmoji = emoji)
        fun location(name: String, address: String) =
            JournalBlock(type = BlockType.LOCATION, locationName = name, locationAddress = address)

        private val gson = Gson()
        private val listType = object : TypeToken<List<JournalBlock>>() {}.type

        fun toJson(blocks: List<JournalBlock>): String = gson.toJson(blocks)
        fun fromJson(json: String): MutableList<JournalBlock> =
            if (json.isBlank()) mutableListOf(text())
            else gson.fromJson(json, listType) ?: mutableListOf(text())
    }
}
