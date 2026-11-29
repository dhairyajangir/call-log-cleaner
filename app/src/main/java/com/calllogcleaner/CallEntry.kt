package com.calllogcleaner

import org.json.JSONObject

data class CallEntry(
    val number: String,
    val name: String?,
    val date: Long,
    val type: Int,
    val duration: Long,
    val presentation: Int,
    val accountComponent: String?,
    val accountId: String?,
) {
    /** Identifies a call independently of its database id, which changes on restore. */
    val key: String get() = "$date|$type|$duration|$number"

    fun toJson(): JSONObject = JSONObject()
        .put("number", number)
        .put("name", name)
        .put("date", date)
        .put("type", type)
        .put("duration", duration)
        .put("presentation", presentation)
        .put("accountComponent", accountComponent)
        .put("accountId", accountId)

    companion object {
        fun fromJson(json: JSONObject) = CallEntry(
            number = json.getString("number"),
            name = json.stringOrNull("name"),
            date = json.getLong("date"),
            type = json.getInt("type"),
            duration = json.getLong("duration"),
            presentation = json.getInt("presentation"),
            accountComponent = json.stringOrNull("accountComponent"),
            accountId = json.stringOrNull("accountId"),
        )

        private fun JSONObject.stringOrNull(field: String): String? =
            if (isNull(field)) null else getString(field)
    }
}
