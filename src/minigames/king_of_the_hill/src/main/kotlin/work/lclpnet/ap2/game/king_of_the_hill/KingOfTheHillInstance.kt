package work.lclpnet.ap2.game.king_of_the_hill

import net.minecraft.ChatFormatting
import net.minecraft.core.component.DataComponents
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.animal.goat.Goat
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.phys.Vec3
import work.lclpnet.ap2.ext.*
import work.lclpnet.ap2.ext.mc.isOf
import work.lclpnet.ap2.ext.mc.playNotifySound
import work.lclpnet.ap2.ext.mc.setBlock
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.ap2.game.base.FFAGameInstance
import work.lclpnet.ap2.game.data.DoubleScoreDataContainer
import work.lclpnet.ap2.game.data.IntScoreDataContainer
import work.lclpnet.ap2.game.util.useDataContainer
import work.lclpnet.ap2.game.util.useOldCombat
import work.lclpnet.ap2.game.util.useTaskTimer
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.util.ItemHelper
import work.lclpnet.ap2.impl.util.world.block_shape.BlockShape
import work.lclpnet.ap2.util.useGameRules
import work.lclpnet.game.impl.prot.ProtectionTypes
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.access.entity.PlayerInventoryAccess
import work.lclpnet.kibu.hook.player.PlayerInventoryHooks
import kotlin.random.Random
import kotlin.random.asJavaRandom
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

val DURATION = 2.minutes + 10.seconds

class KingOfTheHillInstance(gameHandle: MiniGameHandle, level: ServerLevel, map: GameMap) : FFAGameInstance(gameHandle, level, map) {
    
    private val goalTicks = useDataContainer { IntScoreDataContainer(it) }

    /** The final result, which is [goalTicks] converted to seconds. */
    override val data = useDataContainer { DoubleScoreDataContainer(it, detailKey = "ap2.time.seconds") }

    var goalShape: BlockShape? = null

    init {
        useOldCombat()

        goalTicks.register { player, ticks ->
            data.setScore(player, ticks / 20.0)
        }
    }

    override fun prepare() {
        commons().teleportToRandomSpawns(Random.asJavaRandom())
        goalShape = MapUtil.readShape(map, "goal-shape")

        setupSidebarScoreboard(data, format = "%.2fs")

        useGameRules {
            set(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT, 0)
            set(GameRules.ADVANCE_WEATHER, false)
            set(GameRules.FALL_DAMAGE, false)
            set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false)
        }

        commons().addWaypoint(Vec3.atCenterOf(goalShape!!.center()), 0xffd700)
    }

    override fun go() {
        val readShape = MapUtil.readOptShape(map, "spawn-remove-shape")

        readShape?.forEach { pos ->
            level.setBlock(pos, Blocks.AIR)
        }

        val name = translate("knockback_stick").withStyle(ChatFormatting.GOLD)
        val knockback = ItemHelper.getEnchantment(Enchantments.KNOCKBACK, level.registryAccess())

        for (player in players()) {
            val stack = ItemStack(Items.STICK)
            stack.set(DataComponents.ITEM_NAME, name.translateFor(player))
            stack.enchant(knockback, 1)

            player.inventory.setItem(4, stack)
            PlayerInventoryAccess.setSelectedSlot(player, 4)

            player.addEffect(
                MobEffectInstance(
                    MobEffects.RESISTANCE,
                Integer.MAX_VALUE, 255, false, false, false))
        }

        gameHandle.protect { config ->
            ProtectionTypes.ALLOW_DAMAGE.allow(config) { entity, source ->
                entity is ServerPlayer
                        && players().isParticipating(entity)
                        && (source.isOf(DamageTypes.PLAYER_ATTACK) || source.entity is Goat)
            }
        }

        val goats = AggressiveGoats(level, players())

        runEveryTick { ->
            goats.tick()

            val inGoal = players().stream().filter { goalShape!!.contains(it.position()) }.toList()

            if (inGoal.size == 1) {
                val player = inGoal.first()
                val score = goalTicks.addScore(player, 1)

                // only play the sound once per second
                if (goalTicks.getScore(player) % 2 == 0) {
                    val percent = score / DURATION.inWholeTicks.toFloat()
                    val pitch = (1.6f + 0.4f * percent).coerceAtMost(2f)

                    player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.1f, pitch)
                }
            }
        }

        PlayerInventoryHooks.SLOT_CHANGE.registerWith(hooks) { player, i ->
            if (players().isParticipating(player) && i != 4) {
                PlayerInventoryAccess.setSelectedSlot(player, 4)
            }
        }

        useTaskTimer(DURATION).whenDone { winManager.complete() }
    }
}
