package com.example.data

import org.json.JSONArray
import org.json.JSONObject

data class ImportedShortcut(
    val trigger: String,
    val replacement: String,
    val isEnabled: Boolean = true
)

object ShortcutJsonCodec {

    fun exportToJson(shortcuts: List<ShortcutEntity>): String {
        val root = JSONObject()
        root.put("app", "AbDo iL PoLiCe")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val array = JSONArray()
        for (item in shortcuts) {
            val obj = JSONObject()
            obj.put("trigger", item.trigger)
            obj.put("replacement", item.replacement)
            obj.put("isEnabled", item.isEnabled)
            array.put(obj)
        }
        root.put("shortcuts", array)
        return root.toString(2)
    }

    fun importFromJson(rawJson: String): Result<List<ImportedShortcut>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "JSON is empty" }

        val parsed = mutableListOf<ImportedShortcut>()

        when {
            trimmed.startsWith("[") -> {
                val array = JSONArray(trimmed)
                parseArray(array, parsed)
            }
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                if (obj.has("shortcuts") && obj.get("shortcuts") is JSONArray) {
                    parseArray(obj.getJSONArray("shortcuts"), parsed)
                } else {
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = obj.opt(key)
                        if (value is String && key.isNotBlank() && value.isNotEmpty()) {
                            parsed.add(
                                ImportedShortcut(
                                    trigger = key.trim(),
                                    replacement = value,
                                    isEnabled = true
                                )
                            )
                        }
                    }
                }
            }
            else -> throw IllegalArgumentException("Invalid JSON format")
        }

        parsed.filter { it.trigger.isNotBlank() && !it.trigger.any(Char::isWhitespace) && it.replacement.isNotEmpty() }
            .distinctBy { it.trigger }
    }

    private fun parseArray(array: JSONArray, out: MutableList<ImportedShortcut>) {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val trigger = item.optString("trigger", item.optString("shortcut", "")).trim()
            val replacement = item.optString("replacement", item.optString("text", ""))
            val isEnabled = if (item.has("isEnabled")) item.optBoolean("isEnabled", true) else true
            if (trigger.isNotEmpty() && !trigger.any(Char::isWhitespace) && replacement.isNotEmpty()) {
                out.add(
                    ImportedShortcut(
                        trigger = trigger,
                        replacement = replacement,
                        isEnabled = isEnabled
                    )
                )
            }
        }
    }
}
