package foo.starred.ionic.module.impl.general

import com.mojang.blaze3d.platform.NativeImage
import foo.starred.ionic.annotation.impl.LoadableIonicModule
import foo.starred.ionic.api.command.command
import foo.starred.ionic.api.messaging.impl.MessagingAPI.displayAsMod
import foo.starred.ionic.api.network.http.NetworkAPI.download
import foo.starred.ionic.api.storage.JsonStore
import foo.starred.ionic.event.core.on
import foo.starred.ionic.event.impl.GuiEvent
import foo.starred.ionic.event.impl.TickEvent
import foo.starred.kontext.abstraction.client.extension.client
import foo.starred.kontext.abstraction.identifier.MinecraftIdentifier
import foo.starred.kontext.api.storage.impl.generic.extension.boolean
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.client.renderer.texture.DynamicTexture
import java.io.File
import kotlin.random.Random

@LoadableIonicModule
object AutoRat {
    private val file = File(FabricLoader.getInstance().configDir.toFile(), "ionic/rat/jar.png").apply { parentFile?.mkdirs() }
    private val identifier = MinecraftIdentifier.identify("ionic", "rat")

    private val json = JsonStore("rat/config")
    private var enabled by json.boolean("enabled", true)

    private var source: NativeImage? = null
    private var texture: DynamicTexture? = null

    private var order = IntArray(0)
    private var start = 0L
    private var hold = 0L
    private var shown = 0

    init {
        "https://data.starred.foo/ionic/rat.png".download(file) {
            success { file ->
                client.execute {
                    val image0 = file.inputStream().use { NativeImage.read(it) }
                    val image1 = NativeImage(NativeImage.Format.RGBA, image0.width, image0.height, true)
                    val texture1 = DynamicTexture({ identifier.toString() }, image1)

                    client.textureManager.register(identifier, texture1)

                    source = image0
                    texture = texture1
                    order = IntArray(image0.width * image0.height) { it }
                }
            }
        }

        command {
            "debug" / "rat" / "toggle" {
                enabled = !enabled
                "Auto Rat: $enabled".displayAsMod()
            }
        }

        on<TickEvent.Client.End> {
            if (!enabled) return@on
            if (start != 0L) return@on
            if (texture == null) return@on
            if (Random.nextInt(1_728_000) != 0) return@on

            order.shuffle()
            hold = Random.nextLong(1000, 3001)
            start = System.currentTimeMillis()
        }

        on<GuiEvent.Render.Any.Post> {
            if (start == 0L) return@on
            if (!enabled) return@on

            val source = source ?: return@on
            val texture = texture ?: return@on
            val time = System.currentTimeMillis() - start

            update(source, texture, target(time))

            if (time >= 8000 + hold) {
                start = 0L
                return@on
            }

            graphics.blit(RenderPipelines.GUI_TEXTURED, identifier, 0, 0, 0f, 0f, source.width, source.height, source.width, source.height)
        }
    }

    private fun target(time: Long): Int {
        val total = order.size
        if (time < 6000) return (total * time / 6000).toInt()

        val elapsed = time - 6000 - hold
        if (elapsed <= 0) return total
        if (elapsed >= 2000) return 0

        return (total - total * elapsed / 2000).toInt()
    }

    private fun update(source: NativeImage, texture: DynamicTexture, target: Int) {
        if (target == shown) return

        val adding = target > shown
        val range = minOf(shown, target) until maxOf(shown, target)
        val pixels = texture.pixels

        for (i in range) {
            val index = order[i]
            val x = index % source.width
            val y = index / source.width

            pixels.setPixel(x, y, if (adding) source.getPixel(x, y) else 0)
        }

        shown = target
        texture.upload()
    }
}
