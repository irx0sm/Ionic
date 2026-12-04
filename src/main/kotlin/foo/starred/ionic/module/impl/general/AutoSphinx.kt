package foo.starred.ionic.module.impl.general

import foo.starred.ionic.annotation.impl.IonicModuleScope
import foo.starred.ionic.annotation.impl.LoadableIonicModule
import foo.starred.ionic.api.location.island.impl.PresetSkyBlockIsland
import foo.starred.ionic.api.network.http.NetworkAPI.request
import foo.starred.ionic.api.time.IonicScheduler
import foo.starred.ionic.config.dsl.impl.category.ConfigCategory
import foo.starred.ionic.event.impl.MessageEvent
import foo.starred.ionic.module.base.Module
import foo.starred.kontext.abstraction.chat.command.MinecraftCommands

@LoadableIonicModule
@IonicModuleScope(islands = [PresetSkyBlockIsland.HUB])
object AutoSphinx : Module(
    "Auto sphinx",
    "Automatically solves Sphinx's questions",
    ConfigCategory.GENERAL
) {
    private val delay by config.slider("Click delay", 4, 0, 40, "ticks")

    private val questions = mutableMapOf<String, String>()
    private val responses = setOf("Right answer! The Sphinx is intrigued by your superior intellect.", "Wrong answer! Sphinx is infuriated by your inferior intellect!")

    private val option = Regex(""" {3}([A-Z])\) (.+)""")

    private var answer: String? = null

    init {
        "https://data.starred.foo/ionic/sphinx.json".request {
            success<Map<String, String>> {
                questions += it
            }
        }

        on<MessageEvent.Chat.Receive> {
            if (stripped.lastOrNull() == '?') {
                answer = questions[stripped]
                return@on
            }

            if (stripped in responses) {
                answer = null
                return@on
            }

            val expected = answer ?: return@on
            val match = option.matchEntire(stripped)?.groupValues ?: return@on
            if (match[2] != expected) return@on

            answer = null
            IonicScheduler.client(delay + (0..3).random()) {
                MinecraftCommands.server("sphinxanswer ${match[1][0] - 'A'}")
            }
        }
    }
}
