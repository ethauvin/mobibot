/*
 * CommandLoaderTests.kt
 *
 * Copyright (c) 2004-2026 Erik C. Thauvin (erik@thauvin.net)
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *   Redistributions of source code must retain the above copyright notice, this
 *   list of conditions and the following disclaimer.
 *
 *   Redistributions in binary form must reproduce the above copyright notice,
 *   this list of conditions and the following disclaimer in the documentation
 *   and/or other materials provided with the distribution.
 *
 *   Neither the name of this project nor the names of its contributors may be
 *   used to endorse or promote products derived from this software without
 *   specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package net.thauvin.erik.mobibot.commands

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsAtLeast
import assertk.assertions.containsNone
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isSameInstanceAs
import net.thauvin.erik.mobibot.Addons
import net.thauvin.erik.mobibot.Constants
import net.thauvin.erik.mobibot.PluginManager
import net.thauvin.erik.mobibot.commands.seen.Seen
import net.thauvin.erik.mobibot.commands.tell.Tell
import org.pircbotx.hooks.types.GenericMessageEvent
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.*
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test

class CommandLoaderTests {
    private fun newContext(addons: Addons, props: Properties, dir: File): CommandContext {
        val tell = Tell(File(dir, "mobibot.ser").absolutePath)
        val seen = Seen(File(dir, "mobibot-seen.ser").absolutePath)
        return CommandContext(
            props,
            addons,
            "#mobitopia",
            dir.absolutePath,
            "mobibot",
            tell,
            seen,
            listOf(seen, tell)
        )
    }

    private fun newProperties(): Properties {
        return Properties().apply {
            put("feed", "http://example.com/rss.xml")
        }
    }

    private fun createPluginJar(
        dir: File,
        name: String,
        providers: List<String>,
        metadata: Map<String, String>? = null
    ): File {
        val jar = File(dir, name)
        JarOutputStream(FileOutputStream(jar)).use { out ->
            if (metadata != null) {
                out.putNextEntry(JarEntry(PluginManager.PLUGIN_DESCRIPTOR))
                val props = Properties().apply { metadata.forEach { [k, v] -> setProperty(k, v) } }
                val bytes = ByteArrayOutputStream().also { props.store(it, null) }.toByteArray()
                out.write(bytes)
                out.closeEntry()
            }
            out.putNextEntry(JarEntry("META-INF/services/${AbstractCommand::class.java.name}"))
            out.write(providers.joinToString("\n", postfix = "\n").toByteArray())
            out.closeEntry()
        }
        return jar
    }

    @Test
    fun `Load built-in commands through ServiceLoader`() {
        val props = newProperties()
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            val loaded = loader.load()

            assertThat(loaded.map { it.name }).containsAtLeast(
                "mobitopia", "cycle", "info", "modules", "recap", "seen", "tell", "view"
            )
            assertThat(loaded.map { it.javaClass.name }.distinct().size).isEqualTo(loaded.size)
            assertThat(addons.commands()).containsAtLeast(
                "mobitopia", "info", "recap", "seen", "tell", "users", "view"
            )
            assertThat(addons.ops()).containsAtLeast("cycle", "me", "modules", "msg", "nick", "say", "versions")
            assertThat(loaded.any { it === context.seen }).isEqualTo(true)
            assertThat(loaded.any { it === context.tell }).isEqualTo(true)
            assertThat(loaded.first { it.name == "info" }.context).isSameInstanceAs(context)
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Load external command from commands directory`() {
        val props = newProperties()
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            createPluginJar(dir, "test-command.jar", listOf(TestPluginCommand::class.java.name))

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).contains("TestPlugin")
            assertThat(addons.commands()).contains("TestPlugin")
            assertThat(loaded.map { it.javaClass.name }.distinct().size).isEqualTo(loaded.size)
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Load external command with compatible plugin metadata`() {
        val props = newProperties()
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            createPluginJar(
                dir,
                "test-command.jar",
                listOf(TestPluginCommand::class.java.name),
                mapOf(
                    "name" to "Test Plugin",
                    "version" to "1.0",
                    "api-version" to Constants.PLUGIN_API_VERSION
                )
            )

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).contains("TestPlugin")
            assertThat(addons.commands()).contains("TestPlugin")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Skip external command with incompatible plugin metadata`() {
        val props = newProperties()
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            createPluginJar(
                dir,
                "test-command.jar",
                listOf(TestPluginCommand::class.java.name),
                mapOf("api-version" to "999")
            )

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).containsAtLeast("info")
            assertThat(loaded.map { it.name }).doesNotContain("TestPlugin")
            assertThat(addons.commands()).doesNotContain("TestPlugin")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Disabled commands stay disabled when loaded through ServiceLoader`() {
        val props = newProperties().apply { put("disabled-commands", "TestPlugin") }
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            createPluginJar(dir, "test-command.jar", listOf(TestPluginCommand::class.java.name))

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).contains("TestPlugin")
            assertThat(addons.commands()).doesNotContain("TestPlugin")
            assertThat(addons.disabledCommands()).contains("TestPlugin")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Skip invalid external command providers`() {
        val props = newProperties()
        val addons = Addons(props)
        val dir = Files.createTempDirectory("mobibot-commands").toFile()
        val context = newContext(addons, props, dir)
        val loader = CommandLoader(addons, context)

        try {
            createPluginJar(
                dir,
                "invalid-command.jar",
                listOf("net.thauvin.erik.mobibot.commands.DoesNotExist", TestPluginCommand::class.java.name)
            )

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).containsAtLeast("info", "TestPlugin")
            assertThat(addons.commands()).containsNone("DoesNotExist")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }
}

class TestPluginCommand : AbstractCommand() {
    override val name = "TestPlugin"
    override val isOpOnly = false
    override val isPublic = true
    override val isVisible = true

    override fun initialize() {
        addHelp("To test a plugin command:", "%c $name")
    }

    override fun commandResponse(channel: String, args: String, event: GenericMessageEvent) {
    }
}
