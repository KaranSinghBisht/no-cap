package com.no_cap.data.store

private val DIRECTORIES = setOf("grades", "tokens", "reports", "alerts", "receipts")

/** Relative paths under the store directory. Rejects anything that could leave that directory. */
internal object StorePaths {
    fun grade(mint: String, postMinute: Long): String = checkedStorePath("grades/${key(mint)}_$postMinute.json")

    fun token(address: String): String = checkedStorePath("tokens/${key(address)}.json")

    fun report(groupId: Long): String = checkedStorePath("reports/$groupId.json")

    fun notified(): String = checkedStorePath("alerts/notified.json")

    fun watermarks(): String = checkedStorePath("alerts/watermarks.json")

    fun alertCheck(): String = checkedStorePath("alerts/check.json")

    fun receipts(): String = checkedStorePath("receipts/saved.json")

    private fun key(raw: String): String {
        require(raw.isNotEmpty() && raw.all { it.isLetterOrDigit() }) { "Bad cache key" }
        return raw
    }
}

internal fun checkedStorePath(path: String): String {
    val parts = path.split('/')
    require(parts.size == 2 && parts[0] in DIRECTORIES) { "Bad store path" }
    val name = parts[1]
    val nameOk = name.isNotEmpty() && name != "." && name != ".." && !name.contains("..") &&
        name.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
    require(nameOk) { "Bad store path" }
    return path
}
