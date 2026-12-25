package work.lclpnet.ap2.api.config

import org.json.JSONObject
import work.lclpnet.config.json.JsonConfig

/**
 * The general config. Asset repositories are configured separately in `maps.yml` and `songs.yml`.
 */
class Ap2Config() : JsonConfig {  // TODO remove

    @Suppress("UNUSED_PARAMETER")
    constructor(json: JSONObject) : this()

    override fun toJson() = JSONObject()
}
