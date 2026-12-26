@file:JvmName("PropertyUtil")

package work.lclpnet.ap2.impl.map

fun Map<*, *>.optList(key: String): List<*>? = this[key] as? List<*>

fun Map<*, *>.optMap(key: String): Map<*, *>? = this[key] as? Map<*, *>

fun Map<*, *>.optString(key: String): String? = this[key] as? String

fun Map<*, *>.optString(key: String, default: String): String = optString(key) ?: default

fun Map<*, *>.optNumber(key: String): Number? = this[key] as? Number

fun Map<*, *>.optNumber(key: String, default: Number): Number = optNumber(key) ?: default

fun Map<*, *>.optInt(key: String, default: Int): Int = optNumber(key)?.toInt() ?: default

fun Map<*, *>.optFloat(key: String, default: Float): Float = optNumber(key)?.toFloat() ?: default

fun Map<*, *>.optDouble(key: String, default: Double): Double = optNumber(key)?.toDouble() ?: default

fun Map<*, *>.optBoolean(key: String, default: Boolean): Boolean = this[key] as? Boolean ?: default

fun Map<*, *>.getList(key: String): List<*> = optList(key) ?: throw invalidProperty(key, "list")

fun Map<*, *>.getMap(key: String): Map<*, *> = optMap(key) ?: throw invalidProperty(key, "map")

fun Map<*, *>.getString(key: String): String = optString(key) ?: throw invalidProperty(key, "string")

fun Map<*, *>.getNumber(key: String): Number = optNumber(key) ?: throw invalidProperty(key, "number")

private fun Map<*, *>.invalidProperty(key: String, expected: String): IllegalArgumentException {
    val value = this[key] ?: return IllegalArgumentException("Property \"$key\" is undefined")

    return IllegalArgumentException("Property \"$key\" should be a $expected, but is of type ${value.javaClass.simpleName}")
}
