/*
 * ModuleLoaderTests.kt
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

package net.thauvin.erik.mobibot.modules

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsAtLeast
import assertk.assertions.containsNone
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isSameInstanceAs
import assertk.assertions.size
import net.thauvin.erik.mobibot.Addons
import net.thauvin.erik.mobibot.commands.seen.Seen
import net.thauvin.erik.mobibot.commands.tell.Tell
import net.thauvin.erik.mobibot.social.SocialManager
import org.pircbotx.hooks.types.GenericMessageEvent
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.*
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test

class ModuleLoaderTests {
    private fun newContext(addons: Addons, props: Properties): ModuleContext {
        return ModuleContext(props, addons, SocialManager(), Tell("test-tell.ser"), Seen("test-seen.ser"))
    }

    private fun newProperties(): Properties {
        return Properties().apply {
            put("disabled-modules", "CryptoPrices,CurrencyConverter")
        }
    }

    private fun createPluginJar(dir: File, name: String, providers: List<String>): File {
        val jar = File(dir, name)
        JarOutputStream(FileOutputStream(jar)).use { out ->
            out.putNextEntry(JarEntry("META-INF/services/${AbstractModule::class.java.name}"))
            out.write(providers.joinToString("\n", postfix = "\n").toByteArray())
            out.closeEntry()
        }
        return jar
    }

    @Test
    fun `Load built-in modules through ServiceLoader`() {
        val props = newProperties()
        val addons = Addons(props)
        val context = newContext(addons, props)
        val loader = ModuleLoader(addons, context)

        val loaded = loader.load()

        assertThat(loaded.map { it.name }).containsAtLeast("Calc", "Dice", "Ping", "WorldTime", "Mastodon")
        assertThat(loaded.map { it.javaClass.name }.distinct().size).isEqualTo(loaded.size)
        assertThat(addons.modules()).containsAtLeast("Calc", "Dice", "Ping", "WorldTime")
        assertThat(addons.modules()).containsNone("CryptoPrices", "CurrencyConverter")
        assertThat(addons.disabledModules()).containsAtLeast("CryptoPrices", "CurrencyConverter", "Mastodon")
        assertThat(loaded.first { it.name == "Calc" }.context).isSameInstanceAs(context)
    }

    @Test
    fun `Load external module from plugin directory`() {
        val props = newProperties()
        val addons = Addons(props)
        val context = newContext(addons, props)
        val dir = Files.createTempDirectory("mobibot-modules").toFile()
        val loader = ModuleLoader(addons, context)

        try {
            createPluginJar(dir, "test-plugin.jar", listOf(TestPluginModule::class.java.name))

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).contains("TestPlugin")
            assertThat(addons.modules()).contains("TestPlugin")
            assertThat(addons.commands()).contains("testplugin")
            assertThat(loaded.map { it.javaClass.name }.distinct().size).isEqualTo(loaded.size)
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Disabled modules stay disabled when loaded through ServiceLoader`() {
        val props = newProperties().apply { put("disabled-modules", "TestPlugin") }
        val addons = Addons(props)
        val context = newContext(addons, props)
        val dir = Files.createTempDirectory("mobibot-modules").toFile()
        val loader = ModuleLoader(addons, context)

        try {
            createPluginJar(dir, "test-plugin.jar", listOf(TestPluginModule::class.java.name))

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).contains("TestPlugin")
            assertThat(addons.modules()).doesNotContain("TestPlugin")
            assertThat(addons.disabledModules()).contains("TestPlugin")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Skip invalid external module providers`() {
        val props = newProperties()
        val addons = Addons(props)
        val context = newContext(addons, props)
        val dir = Files.createTempDirectory("mobibot-modules").toFile()
        val loader = ModuleLoader(addons, context)

        try {
            createPluginJar(
                dir,
                "invalid-plugin.jar",
                listOf("net.thauvin.erik.mobibot.modules.DoesNotExist", TestPluginModule::class.java.name)
            )

            val loaded = loader.load(dir)

            assertThat(loaded.map { it.name }).containsAtLeast("Calc", "TestPlugin")
        } finally {
            loader.close()
            dir.deleteRecursively()
        }
    }
}

class TestPluginModule : AbstractModule() {
    override val name = "TestPlugin"

    override fun initialize() {
        addCommand("testplugin")
    }

    override fun commandResponse(channel: String, cmd: String, args: String, event: GenericMessageEvent) {
    }
}
