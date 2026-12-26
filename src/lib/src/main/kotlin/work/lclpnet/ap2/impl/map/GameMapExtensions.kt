@file:JvmName("GameMapExtensions")

package work.lclpnet.ap2.impl.map

import net.minecraft.resources.Identifier
import work.lclpnet.game.map.GameMapProps

/**
 * The [Identifier] of the map, derived from its asset path.
 * The first path segment is the namespace, e.g. `ap2/spleef/arena` becomes `ap2:spleef/arena`.
 */
val GameMapProps.levelId: Identifier
    get() = Identifier.fromNamespaceAndPath(id.substringBefore('/'), id.substringAfter('/', ""))

/**
 * The asset id that corresponds to the [Identifier], e.g. `ap2:spleef/arena` becomes `ap2/spleef/arena`.
 * Inverse of [levelId].
 */
val Identifier.assetId: String
    get() = "$namespace/$path"
