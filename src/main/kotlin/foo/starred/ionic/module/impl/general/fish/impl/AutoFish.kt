@file:Suppress("ObjectPrivatePropertyName")

package foo.starred.ionic.module.impl.general.fish.impl

import foo.starred.ionic.annotation.impl.IonicModuleScope
import foo.starred.ionic.annotation.impl.LoadableIonicModule
import foo.starred.ionic.api.player.generic.GenericPlayerAPI
import foo.starred.ionic.api.player.movement.MovementPlayerAPI
import foo.starred.ionic.api.player.rotation.RotationPlayerAPI
import foo.starred.ionic.api.time.IonicScheduler
import foo.starred.ionic.config.dsl.impl.category.ConfigCategory
import foo.starred.ionic.event.impl.EntityEvent
import foo.starred.ionic.event.impl.MessageEvent
import foo.starred.ionic.event.impl.TickEvent
import foo.starred.ionic.module.base.Module
import foo.starred.ionic.module.impl.general.fish.action.AutoFishSwapAction
import foo.starred.ionic.module.impl.general.fish.data.AutoFishSeaCreatureData
import foo.starred.kbus.extensions.runWhen
import foo.starred.kontext.abstraction.client.extension.client
import foo.starred.kontext.abstraction.inventory.MinecraftInventory
import foo.starred.kontext.api.format.extension.string.stripped
import foo.starred.kontext.api.item.extension.get
import foo.starred.kontext.api.item.resolver.impl.GenericKontextItemDataResolver
import net.minecraft.tags.FluidTags
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.projectile.FishingHook
import net.minecraft.world.item.Items
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import kotlin.random.Random

@LoadableIonicModule
@IonicModuleScope(skyblock = true)
object AutoFish : Module(
    "Auto fish",
    "Helper features for fishing.",
    ConfigCategory.GENERAL
) {
    private val pull by config.group("Auto pull", false)
    private val `pull$enabled` by pull.switch("Enable auto pull", true)
    private val `pull$delay` by pull.slider("Delay", 1, 0, 5, "ticks")
    private val `pull$variance` by pull.slider("Delay variance", 0, 0, 3, "ticks")

    private val recast by config.group("Auto recast", false)
    private val `recast$enabled` = recast.switch("Enable auto recast")
        .description("Checks if the fishing rod is already being used, and uses it if not")
        .unique($$"recast$enabled")
    private val `recast$check` by recast.switch("Recast check")
    private val `recast$checkInterval` by recast.slider("Check interval", 300, 1, 600, "ticks")
    private val `recast$delay` by recast.slider("Recast delay", 1, 0, 10, "ticks")
    private val `recast$variance` by recast.slider("Delay variance", 0, 0, 5, "ticks")

    private val ability by config.group("Auto ability", false)
    private val `ability$enabled` = ability.switch("Enable auto ability")
        .description("Automatically uses items like Hyperion")
        .unique($$"hyperion$enabled")
    private val `ability$type` by ability.selector("Selected ability", AutoFishSwapAction.entries.map { it.display })
    private val `ability$clicks` by ability.slider("Number of clicks", 2, 1, 20)
    private val `ability$spread` by ability.slider("Look back variation", 2, 0, 10, "degrees")
    private val `ability$recast` by ability.slider("Recast delay", 4, 0, 20, "ticks")
    private val `ability$every` by ability.slider("Catches before ability", 1, 1, 10)

    private val fb by config.group("Auto FB", false)
    private val `fb$enabled` = fb.switch("Enable auto FB")
        .description("Moves the player if you're wearing FB")
        .unique($$"fb$enabled")
    private val `fb$move` by fb.slider("Move every", 20, 5, 40, "seconds")

    private val blacklist = setOf("SOUL_WHIP", "FLAMING_FLAY", "GRAPPLING_HOOK")

    private var bobber: FishingHook? = null
    private var `fb$last` = 0
    private var `ability$catches` = 0

    init {
        on<EntityEvent.Load> {
            val entity = entity as? FishingHook ?: return@on
            val player = client.player ?: return@on

            if (entity.owner != player) return@on
            if (!check()) return@on

            bobber = entity
        }

        on<EntityEvent.Update.Named> {
            if (!`pull$enabled`) return@on

            val hook = bobber ?: return@on
            if (component.stripped() != "!!!") return@on
            if (entity.distanceTo(hook) > 2f) return@on

            val delay = (`pull$delay` + (0..`pull$variance`).random()).coerceAtLeast(0)
            IonicScheduler.client(delay, true) {
                GenericPlayerAPI.use()
                recast()
            }
        }

        on<EntityEvent.Unload> {
            val entity = entity as? FishingHook ?: return@on
            if (entity != bobber) return@on

            bobber = null
        }

        on<MessageEvent.Chat.Receive> {
            if (AutoFishSeaCreatureData.find(stripped) == null) return@on

            `ability$catches`++
            if (`ability$catches` % `ability$every` != 0) return@on

            val selected = AutoFishSwapAction.entries.getOrNull(`ability$type`) ?: return@on
            val slot = selected.tryFind() ?: return@on

            selected.action(slot) { yaw, pitch, last ->
                use(`ability$clicks`, selected.rotate, last, yaw, pitch)
            }
        }.runWhen(`ability$enabled`.state)

        on<TickEvent.Client.Start> {
            if (++`fb$last` < `fb$move` * 20) return@on
            `fb$last` = 0

            val player = client.player ?: return@on
            if (player.getItemBySlot(EquipmentSlot.HEAD)
                    .get<GenericKontextItemDataResolver.ID, String>() != "FROZEN_BLAZE_HELMET"
            ) return@on

            val boolean = Random.nextBoolean()
            val first = if (boolean) MovementPlayerAPI::left else MovementPlayerAPI::right
            val second = if (boolean) MovementPlayerAPI::right else MovementPlayerAPI::left

            IonicScheduler.sequence {
                client((1..3).random(), true)
                first(true)

                val random = (1..3).random()
                client(random, true)
                first(false)
                second(true)

                client(random, true)
                second(false)
            }
        }.runWhen(`fb$enabled`.state)

        on<TickEvent.Client.Start> {
            if (!`recast$check`) return@on
            if (ticks % `recast$checkInterval` != 0) return@on
            if (bobber?.isAlive == true) return@on
            if (!check()) return@on
            if (!fluid()) return@on

            GenericPlayerAPI.use()
        }.runWhen(`recast$enabled`.state)
    }

    private fun use(remaining: Int, rotate: Boolean, slot: Int, yaw: Float, pitch: Float) {
        IonicScheduler.sequence {
            repeat(remaining.coerceAtLeast(1)) {
                GenericPlayerAPI.use()
                client((2..5).random(), true)
            }

            MinecraftInventory.selected = slot

            if (rotate) {
                RotationPlayerAPI.smooth(
                    yaw + (Random.nextFloat() * 2f - 1f) * `ability$spread`,
                    pitch + (Random.nextFloat() * 2f - 1f) * `ability$spread`,
                    150
                )
            }

            client(`ability$recast`, true)
            recast()
        }
    }

    private fun recast() {
        if (!`recast$enabled`.value) return

        val recast = 2 + `recast$delay` + (0..`recast$variance`).random()
        IonicScheduler.client(recast, true) {
            if (!check()) return@client

            val player = client.player ?: return@client
            if (player.fishing?.currentState == FishingHook.FishHookState.BOBBING) return@client

            GenericPlayerAPI.use()
        }
    }

    private fun check(): Boolean {
        val player = client.player ?: return false

        val held = player.mainHandItem.takeIf { !it.isEmpty } ?: return false
        if (held.item != Items.FISHING_ROD) return false

        val id = held.get<GenericKontextItemDataResolver.ID, String>() ?: return false
        if (id in blacklist) return false

        return true
    }

    private fun fluid(): Boolean {
        val player = client.player ?: return false
        if (player.isEyeInFluid(FluidTags.WATER) || player.isEyeInFluid(FluidTags.LAVA)) return true

        val level = player.level()
        val start = player.eyePosition
        val end = start.add(player.lookAngle.scale(20.0))

        val hit = level.clip(
            ClipContext(
                start,
                end,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY,
                player
            )
        )
        if (hit.type != HitResult.Type.BLOCK) return false

        return !level.getFluidState(hit.blockPos).isEmpty
    }
}
