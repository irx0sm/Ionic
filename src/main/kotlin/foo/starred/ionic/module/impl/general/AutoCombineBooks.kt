@file:Suppress("ObjectPrivatePropertyName")

package foo.starred.ionic.module.impl.general

import com.mojang.blaze3d.platform.InputConstants
import foo.starred.ionic.annotation.impl.IonicModuleScope
import foo.starred.ionic.annotation.impl.LoadableIonicModule
import foo.starred.ionic.api.command.command
import foo.starred.ionic.api.messaging.impl.MessagingAPI.displayAsMod
import foo.starred.ionic.api.time.IonicScheduler
import foo.starred.ionic.config.dsl.impl.category.ConfigCategory
import foo.starred.ionic.event.impl.GuiEvent
import foo.starred.ionic.module.base.Module
import foo.starred.kbus.extensions.runWhen
import foo.starred.kontext.abstraction.gui.MinecraftGui
import foo.starred.kontext.abstraction.inventory.MinecraftInventory
import foo.starred.kontext.api.data.Observable
import foo.starred.kontext.api.item.data.enchant.SkyBlockItemEnchant
import foo.starred.kontext.api.item.extension.get
import foo.starred.kontext.api.item.resolver.impl.SkyBlockEnchantKontextItemDataResolver
import foo.starred.kontext.api.scheduling.scheduler.data.tasks.base.SchedulerTask
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.Items
import kotlin.collections.singleOrNull

@LoadableIonicModule
@IonicModuleScope(skyblock = true)
object AutoCombineBooks : Module(
    "Auto combine books",
    "Automatically combines enchanted books",
    ConfigCategory.GENERAL
) {
    private val keybind by config.keybind("Toggle keybind")

    private val delays by config.group("Delays", false)
    private val `delays$move` by delays.slider("Move delay", 4, 1, 10, "ticks")
    private val `delays$result` by delays.slider("Result delay", 11, 1, 40, "ticks")
    private val `delays$variance` by delays.slider("Delay variance", 2, 0, 5, "ticks")

    private val open = Observable(false)

    private var task: SchedulerTask? = null

    init {
        command {
            "auto" / "combine" {
                if (!enabled) return@invoke "Please enable the feature \"Auto combine books\"!".displayAsMod()
                if (MinecraftGui.container?.title?.string != "Anvil") return@invoke "Not in an Anvil!".displayAsMod()

                "Trying to combine books...".displayAsMod()
                combine()
            }
        }

        on<GuiEvent.Open.Container> {
            reset()
            open.value = stripped == "Anvil"
        }

        on<GuiEvent.Close.Any> {
            open.value = false
            reset()
        }

        on<GuiEvent.Input.Key.Press> {
            if (keybind.type != InputConstants.Type.KEYSYM) return@on
            if (keybind.value != keyEvent.key) return@on

            combine()
        }.runWhen(open)

        on<GuiEvent.Input.Mouse.Press> {
            if (keybind.type != InputConstants.Type.MOUSE) return@on
            if (keybind.value != keyEvent.buttonInfo.button) return@on

            combine()
        }.runWhen(open)
    }

    private fun combine() {
        if (task != null) {
            reset()
            "Stopped combining books!".displayAsMod()
            return
        }

        task = IonicScheduler.sequence {
            client(1, true)

            while (open.value) {
                val container = MinecraftGui.container ?: break
                val slots = pair(container)

                if (slots == null) {
                    "No more matching books to combine!".displayAsMod()
                    break
                }

                MinecraftGui.click(container.menu.containerId, slots.first, clickType = ContainerInput.QUICK_MOVE)

                client(delay(`delays$move`), true)
                MinecraftGui.click(container.menu.containerId, slots.second, clickType = ContainerInput.QUICK_MOVE)

                client(delay(`delays$result`), true)

                if (container.menu.slots.getOrNull(13)?.item?.item != Items.ENCHANTED_BOOK) {
                    "Failed to combine books!".displayAsMod()
                    break
                }

                repeat(2) {
                    MinecraftGui.click(container.menu.containerId, 22)
                    client(delay(`delays$result`), true)
                }
            }

            task = null
        }
    }

    private fun pair(container: AbstractContainerScreen<*>): Pair<Int, Int>? {
        val inventory = MinecraftInventory.instance ?: return null
        val map = HashMap<SkyBlockItemEnchant, Int>(48)

        for (slot in container.menu.slots) {
            if (slot.container !== inventory) continue
            if (slot.item.item != Items.ENCHANTED_BOOK) continue

            val enchant = slot.item.get<SkyBlockEnchantKontextItemDataResolver, List<SkyBlockItemEnchant>>()?.singleOrNull() ?: continue
            if (enchant.level == 5) continue
            if (enchant.level == 10) continue

            val last = map.put(enchant, slot.index) ?: continue
            return last to slot.index
        }

        return null
    }

    private fun delay(delay: Int): Int {
        return delay + (0..`delays$variance`).random()
    }

    private fun reset() {
        task?.cancel()
        task = null
    }
}
