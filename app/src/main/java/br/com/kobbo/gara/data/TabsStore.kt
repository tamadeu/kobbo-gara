package br.com.kobbo.gara.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda as abas normais (nunca as privadas) para reabrir o app de onde parou. */
class TabsStore(context: Context) {

    data class SavedTab(val url: String?, val title: String, val state: String?)

    private val file = File(context.filesDir, "tabs.json")

    fun load(): Pair<List<SavedTab>, Int> {
        if (!file.exists()) return emptyList<SavedTab>() to 0
        return try {
            val root = JSONObject(file.readText())
            val array = root.getJSONArray("tabs")
            val tabs = List(array.length()) { i ->
                val o = array.getJSONObject(i)
                SavedTab(
                    url = o.optString("url").ifEmpty { null },
                    title = o.optString("title"),
                    state = o.optString("state").ifEmpty { null },
                )
            }
            tabs to root.optInt("selected", tabs.lastIndex)
        } catch (e: Exception) {
            emptyList<SavedTab>() to 0
        }
    }

    @Synchronized
    fun save(tabs: List<SavedTab>, selected: Int) {
        val array = JSONArray()
        tabs.forEach { t ->
            array.put(JSONObject().apply {
                put("url", t.url ?: "")
                put("title", t.title)
                put("state", t.state ?: "")
            })
        }
        val json = JSONObject().put("selected", selected).put("tabs", array).toString()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json)
        tmp.renameTo(file)
    }
}
