package work.lclpnet.ap2.game.treasure_hunter

import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionResult
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.Explosion
import net.minecraft.world.level.Level
import net.minecraft.world.level.ServerExplosion
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.api.stats.CommonStats
import work.lclpnet.ap2.api.stats.CommonStats.BlocksBroken
import work.lclpnet.ap2.core.mixin.ServerExplosionAccessor
import work.lclpnet.ap2.ext.commands
import work.lclpnet.ap2.ext.hooks
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.FFAGameInstance
import work.lclpnet.ap2.game.data.CombinedDataContainer
import work.lclpnet.ap2.game.data.IntScoreDataContainer
import work.lclpnet.ap2.game.data.OrderedDataContainer
import work.lclpnet.ap2.game.data.type.PlayerRef
import work.lclpnet.ap2.game.util.useDataContainer
import work.lclpnet.ap2.game.util.useFFAStats
import work.lclpnet.ap2.game.util.useSurvivalMode
import work.lclpnet.ap2.game.util.useTaskDisplay
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.util.ItemHelper
import work.lclpnet.ap2.impl.util.ItemHelper.unbreakable
import work.lclpnet.ap2.impl.util.world.ExplosionUtil
import work.lclpnet.ap2.util.useGameRules
import work.lclpnet.gaco.core.util.ThreadUtil.executeOn
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.gaco.scene.ServerWorldMountContext
import work.lclpnet.gaco.scene.physics.EntityCollisionManager
import work.lclpnet.gaco.scene.physics.EntityRefRigidBody
import work.lclpnet.game.impl.prot.ProtectionTypes
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.access.entity.PlayerInventoryAccess
import work.lclpnet.kibu.access.entity.ServerPlayerAccess
import work.lclpnet.kibu.hook.entity.PlayerInteractionHooks
import work.lclpnet.kibu.physics.api.event.collision.PhysicsSpaceEvents
import work.lclpnet.kibu.physics.impl.bullet.collision.body.ElementRigidBody
import work.lclpnet.kibu.physics.impl.bullet.math.Convert.toBullet
import work.lclpnet.kibu.physics.impl.bullet.thread.PhysicsThread
import work.lclpnet.kibu.scheduler.Ticks
import java.util.*
import kotlin.math.floor
import kotlin.math.ln

private const val COIN_CHANCE = 0.025f
private const val MIN_TRAPS = 1
private const val MAX_TRAPS = 4
private const val EXTRA_TRAP_CHANCE = 0.55f
private const val TRAP_EXPLOSION_POWER = 4f
private const val TRAP_CHAIN_DELAY_TICKS = 5
private const val DEBRIS_IMPULSE = 120.0
private const val DEBRIS_MAX_IMPULSE = 100.0
private const val DEBRIS_ORIGIN_DEPTH = 2.0
const val DEBRIS_MIN_REST_SECONDS = 0.5
const val DEBRIS_MAX_REST_SECONDS = 1.5

class TreasureHunterInstance(gameHandle: MiniGameHandle, level: ServerLevel, map: GameMap) : FFAGameInstance(gameHandle, level, map) {

    private val random = Random()
    private val foundChest = OrderedDataContainer(PlayerRef::create)
    private val score = IntScoreDataContainer(PlayerRef::create)
    override val data = useDataContainer { CombinedDataContainer(listOf(foundChest, score)) }
    private val materials = HashSet<BlockState>()
    private val traps = HashSet<BlockPos>()
    private val scene = Scene(ServerWorldMountContext(level))
    private val stats = useFFAStats(winManager, score, CommonStats.IntScore, listOf(
        BlocksBroken
    ))

    init {
        useSurvivalMode()
    }

    override fun prepare() {
        useGameRules {
            set(GameRules.BLOCK_DROPS, false)
            set(GameRules.ENTITY_DROPS, false)
        }

        MapUtil.readBlockStates(map.properties.getList("materials"), materials, gameHandle.logger)

        val participants = gameHandle.participants
        val translations = gameHandle.translations

        scene.animate(1, gameHandle.rootScheduler)

        setupPlayerCollisions()

        PlayerInteractionHooks.USE_BLOCK.registerWith(hooks) { player, world, _, hitResult ->
            if (player !is ServerPlayer || !participants.isParticipating(player)) {
                return@registerWith InteractionResult.PASS
            }

            val isTrap = hitResult.blockPos in traps

            if (!isTrap && !world.getBlockState(hitResult.blockPos).isOf(Blocks.CHEST)) {
                return@registerWith InteractionResult.PASS
            }

            if (winManager.gameOver) {
                return@registerWith InteractionResult.FAIL
            }

            if (isTrap) {
                explodeTrap(hitResult.blockPos)
                player.playNotifySound(SoundEvents.BLAZE_HURT, SoundSource.HOSTILE, 0.5f, 1.5f)
                player.addEffect(MobEffectInstance(MobEffects.BLINDNESS, Ticks.seconds(3), 1, false, false))
                return@registerWith InteractionResult.SUCCESS_SERVER
            }

            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.2f, 1.8f)
            player.playNotifySound(SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.2f, 0.5f)

            val scoreEntry = score.getEntry(player)
                ?.toText(translations)
                ?: Component.literal("-")

            val detail = translations.translateText("found_treasure", scoreEntry)
            foundChest.add(player, detail)
            winManager.complete()

            InteractionResult.SUCCESS_SERVER
        }

        PlayerInteractionHooks.BREAK_BLOCK.registerWith(hooks) { world, player, pos, state, _ ->
            if (player !is ServerPlayer || !participants.isParticipating(player)) {
                return@registerWith true
            }

            stats.increment(player, BlocksBroken)

            if (materials.contains(state) && random.nextFloat() < COIN_CHANCE) {
                spawnCoin(pos, world)
            }

            true
        }

        placeChests()

        useTaskDisplay()

        DebrisCommand(scene, random).register(commands)
    }

    override fun go() {
        gameHandle.protect { config ->
            ProtectionTypes.BREAK_BLOCKS.allow(config) { entity, pos ->
                val state = entity.level().getBlockState(pos)
                materials.contains(state)
            }

            ProtectionTypes.PICKUP_ITEM.allow(config) { player, item ->
                if (player is ServerPlayer && item.item.isOf(Items.SUNFLOWER)) {
                    item.discard()
                    giveCoin(player)
                }

                false
            }
        }

        giveShovelsToPlayers()
    }

    /** Lets players push debris around. */
    private fun setupPlayerCollisions() {
        PhysicsSpaceEvents.ELEMENT_ADDED.registerWith(hooks) { _, body ->
            if (body is EntityRefRigidBody) {
                body.setTerrainLoadingEnabled(false)
                body.buoyancyType = ElementRigidBody.BuoyancyType.NONE
                body.dragType = ElementRigidBody.DragType.NONE
            }
        }

        EntityCollisionManager(level) { gameHandle.participants }.init(gameHandle.scheduler)
    }

    private fun spawnCoin(pos: BlockPos, world: Level) {
        val coin = ItemEntity(world, pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble(), ItemStack(Items.SUNFLOWER))
        world.addFreshEntity(coin)
    }

    private fun giveCoin(player: ServerPlayer) {
        ServerPlayerAccess.playSoundToPlayer(player, SoundEvents.ARROW_HIT_PLAYER, SoundSource.BLOCKS, 0.7f, 1.55f)
        commons().addScore(player, 1, score)
    }

    private fun giveShovelsToPlayers() {
        val efficiency = ItemHelper.getEnchantment(Enchantments.EFFICIENCY, level.registryAccess())

        for (player in gameHandle.participants) {
            val stack = unbreakable(ItemStack(Items.IRON_SHOVEL))
            stack.enchant(efficiency, 4)

            val inventory = player.inventory
            inventory.setItem(4, stack)
            PlayerInventoryAccess.setSelectedSlot(player, 4)
        }
    }

    private fun placeChests() {
        val box = MapUtil.readBox(map.properties.getList("chest-area"))
        val chestAreaList = ArrayList<BlockPos>()

        for (block in box) {
            val state = level.getBlockState(block)
            if (materials.contains(state)) {
                chestAreaList.add(block.immutable())
            }
        }

        chestAreaList.shuffle(random)

        level.setBlockAndUpdate(chestAreaList.first(), Blocks.CHEST.defaultBlockState())

        for (pos in chestAreaList.drop(1).take(randomTrapCount())) {
            level.setBlockAndUpdate(pos, Blocks.TRAPPED_CHEST.defaultBlockState())
            traps.add(pos)
        }
    }

    private fun randomTrapCount(): Int {
        val p = random.nextDouble()
        val count = floor(ln(p) / ln(EXTRA_TRAP_CHANCE.toDouble())).toInt()

        return count.coerceIn(MIN_TRAPS, MAX_TRAPS)
    }

    private fun explodeTrap(pos: BlockPos) {
        // may have been set off already
        if (!traps.remove(pos)) return

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())

        val center = Vec3.atCenterOf(pos)
        val explosion = ServerExplosion(
            level,
            null,
            null,
            null,
            center,
            TRAP_EXPLOSION_POWER,
            false,
            Explosion.BlockInteraction.KEEP
        )

        @Suppress("KotlinConstantConditions")
        val access = explosion as ServerExplosionAccessor
        val debris = ArrayList<Pair<BlockPos, BlockState>>()

        for (affectedPos in access.invokeCalculateExplodedPositions()) {
            if (affectedPos in traps) {
                gameHandle.scheduler.timeout(TRAP_CHAIN_DELAY_TICKS) { ->
                    explodeTrap(affectedPos)
                }
                continue
            }

            val state = level.getBlockState(affectedPos)

            // the real chest is never part of the materials
            if (state in materials) {
                debris.add(affectedPos to state)
            }
        }

        for ([debrisPos, _] in debris) {
            level.setBlockAndUpdate(debrisPos, Blocks.AIR.defaultBlockState())
        }

        ExplosionUtil.sendExplosion(level, explosion, ParticleTypes.EXPLOSION_EMITTER)

        executeOn(PhysicsThread.get(level)) {
            for ([debrisPos, state] in debris) {
                spawnDebris(debrisPos, state, center)
            }
        }
    }

    private fun spawnDebris(blockPos: BlockPos, state: BlockState, explosionCenter: Vec3) {
        val pos = Vec3.atCenterOf(blockPos)

        // push away from below the trap, otherwise most of the debris would be pressed into the crater floor
        val offset = pos.subtract(explosionCenter.subtract(0.0, DEBRIS_ORIGIN_DEPTH, 0.0))

        // the impulse decreases with distance
        val strength = (DEBRIS_IMPULSE * TRAP_EXPLOSION_POWER / offset.length().coerceAtLeast(1.0))
            .coerceAtMost(DEBRIS_MAX_IMPULSE)

        val impulse = offset.normalize().scale(strength)

        val restSeconds = random.nextDouble(DEBRIS_MIN_REST_SECONDS, DEBRIS_MAX_REST_SECONDS)

        val obj = DebrisBlock(scene, state, level, restSeconds)
        obj.position.set(pos.x, pos.y, pos.z)

        obj.rigidBody.setPhysicsLocation(toBullet(pos))
        obj.rigidBody.applyCentralImpulse(toBullet(impulse))

        scene.add(obj)
    }
}
