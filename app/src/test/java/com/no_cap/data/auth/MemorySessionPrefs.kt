package com.no_cap.data.auth

class MemorySessionPrefs : SessionPrefs {
    private val values = HashMap<String, String>()

    override fun get(key: String): String? = values[key]

    override fun put(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
    }
}
