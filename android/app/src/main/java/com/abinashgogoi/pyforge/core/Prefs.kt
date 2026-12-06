package com.abinashgogoi.pyforge.core

import android.content.Context

class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("pyforge.settings", Context.MODE_PRIVATE)

    var theme: String
        get() = sp.getString("theme", "dark") ?: "dark"
        set(value) = sp.edit().putString("theme", value).apply()

    var fontSize: Int
        get() = sp.getInt("fontSize", 14).coerceIn(10, 28)
        set(value) = sp.edit().putInt("fontSize", value.coerceIn(10, 28)).apply()

    var tabSize: Int
        get() = sp.getInt("tabSize", 4).coerceIn(2, 8)
        set(value) = sp.edit().putInt("tabSize", value.coerceIn(2, 8)).apply()

    var wrap: Boolean
        get() = sp.getBoolean("wrap", true)
        set(value) = sp.edit().putBoolean("wrap", value).apply()

    var lineNumbers: Boolean
        get() = sp.getBoolean("lineNumbers", true)
        set(value) = sp.edit().putBoolean("lineNumbers", value).apply()

    var autosave: Boolean
        get() = sp.getBoolean("autosave", true)
        set(value) = sp.edit().putBoolean("autosave", value).apply()

    var softToolbar: Boolean
        get() = sp.getBoolean("softToolbar", true)
        set(value) = sp.edit().putBoolean("softToolbar", value).apply()

    var deviceRoots: List<String>
        get() = sp.getString("deviceRoots", "")?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(value) = sp.edit().putString("deviceRoots", value.joinToString("\n")).apply()

    fun addDeviceRoot(uri: String) {
        val current = deviceRoots.toMutableList()
        if (!current.contains(uri)) {
            current.add(uri)
            deviceRoots = current
        }
    }

    fun removeDeviceRoot(uri: String) {
        deviceRoots = deviceRoots.filterNot { it == uri }
    }
}
