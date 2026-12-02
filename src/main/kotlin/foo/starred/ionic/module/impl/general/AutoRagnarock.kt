@file:Suppress("Unused", "ObjectPrivatePropertyName")

package foo.starred.ionic.module.impl.general

import com.mojang.blaze3d.platform.InputConstants
import foo.starred.ionic.annotation.impl.IonicModuleScope
import foo.starred.ionic.annotation.impl.LoadableIonicModule
import foo.starred.ionic.api.command.command
import foo.starred.ionic.api.messaging.impl.MessagingAPI.displayAsMod
import foo.starred.ionic.api.player.generic.GenericPlayerAPI
import foo.starred.ionic.api.time.IonicScheduler
import foo.starred.ionic.config.dsl.impl.category.ConfigCategory
import foo.starred.ionic.event.impl.InputEvent
import foo.starred.ionic.event.impl.MessageEvent
import foo.starred.ionic.module.base.Module
import foo.starred.kbus.extensions.runWhen
import foo.starred.kontext.abstraction.client.extension.client
import foo.starred.kontext.abstraction.gui.MinecraftGui
import foo.starred.kontext.abstraction.inventory.MinecraftInventory
import foo.starred.kontext.api.data.Observable
import foo.starred.kontext.api.item.extension.get
import foo.starred.kontext.api.item.resolver.impl.GenericKontextItemDataResolver
import foo.starred.kontext.api.scheduling.scheduler.data.tasks.base.SchedulerTask

@LoadableIonicModule
@IonicModuleScope(skyblock = true)
object AutoRagnarock : Module(
    "Auto ragnarock",
    "Automatically casts ragnarock axe and swaps back.",
    ConfigCategory.GENERAL
) {
    private val _unused by config.information("Command: <red>/ionic auto ragnarock")

    private val keybind by config.keybind("Keybind")
    private val swapback by config.switch("Swap back")

    private val delays by config.group("Delays", false)
    private val `delays$swap` by delays.slider("Swap delay", 1, 1, 5, "ticks")
    private val `delays$click` by delays.slider("Click delay", 1, 1, 5, "ticks")
    private val `delays$variance` by delays.slider("Delay variance", 2, 1, 5, "ticks")

    private val swapping = Observable(false)

    private var task: SchedulerTask? = null
    private var original = -1

    init {
        command {
            "auto" / "ragnarock" {
                if (!enabled) return@invoke "Please enable the feature \"Auto ragnarock\"!".displayAsMod()
                if (MinecraftGui.screen != null) return@invoke "Can't swap while in a screen!".displayAsMod()

                "Executing auto ragnarock...".displayAsMod()
                swap()
            }
        }

        on<MessageEvent.ActionBar> {
            if (!stripped.endsWith("NOT ENOUGH MANA")) return@on

            val held = client.player?.mainHandItem ?: return@on
            if (held.get<GenericKontextItemDataResolver.ID, String>() != "RAGNAROCK_AXE") return@on

            fail()
            "Not enough mana to activate ragnarock! Swapping back...".displayAsMod()
        }.runWhen(swapping)

        on<MessageEvent.Chat.Receive> {
            if (!stripped.startsWith("This ability is on cooldown for") && !stripped.startsWith("Ragnarock was cancelled due to ")) return@on

            val held = client.player?.mainHandItem ?: return@on
            if (held.get<GenericKontextItemDataResolver.ID, String>() != "RAGNAROCK_AXE") return@on

            fail()
            "Failed to activate ragnarock! Swapping back...".displayAsMod()
        }.runWhen(swapping)

        on<InputEvent.Keyboard.Press> {
            if (keybind.type != InputConstants.Type.KEYSYM) return@on
            if (keybind.value != keyEvent.key) return@on
            if (MinecraftGui.screen != null) return@on

            swap()
        }

        on<InputEvent.Mouse.Press> {
            if (keybind.type != InputConstants.Type.MOUSE) return@on
            if (keybind.value != buttonInfo.button) return@on
            if (MinecraftGui.screen != null) return@on

            swap()
        }
    }

    private fun swap() {
        if (swapping.value) return "Already executing auto ragnarock!".displayAsMod()

        val ragnarock = MinecraftInventory.hotbar?.indexOfFirst { it.get<GenericKontextItemDataResolver.ID, String>() == "RAGNAROCK_AXE" }?.takeIf { it != -1 } ?: return
        val original = MinecraftInventory.instance?.selectedSlot?.also { original = it } ?: return

        swapping.value = true

        task = IonicScheduler.sequence {
            client(delay(`delays$swap`), true)
            MinecraftInventory.selected = ragnarock

            client(delay(`delays$click`), true)
            GenericPlayerAPI.use()

            if (swapback) {
                server(65)
                client(delay(`delays$swap`), true)
                MinecraftInventory.selected = original
            }

            swapping.value = false
            task = null
        }
    }

    private fun fail() {
        if (!swapping.value) return
        swapping.value = false

        task?.cancel()
        task = null

        IonicScheduler.client(delay(`delays$swap`), true) {
            MinecraftInventory.selected = original
        }
    }

    private fun delay(delay: Int): Int {
        return (delay..delay + `delays$variance`).random()
    }
}
