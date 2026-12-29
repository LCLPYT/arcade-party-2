package work.lclpnet.ap2.dragons

import work.lclpnet.ap2.impl.map.schema.CommonMapSchema
import work.lclpnet.ap2.impl.map.schema.MapSchema
import work.lclpnet.ap2.impl.map.schema.Property
import work.lclpnet.gaco.ds.BlockBox
import work.lclpnet.kibu.hook.util.PositionRotation

@MapSchema(namespace = "ap2", id = "dragons", name = "Dragons")
class DragonEscapeMapSchema : CommonMapSchema() {

    @Property(name = "Map bounds")
    val mapBounds: BlockBox? = null

    @Property(name = "Dragons spawn")
    val dragonsSpawn: PositionRotation? = null
}