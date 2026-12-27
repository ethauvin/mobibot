/*
 * AddonsTests.kt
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

package net.thauvin.erik.mobibot

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import net.thauvin.erik.mobibot.commands.AbstractCommand
import net.thauvin.erik.mobibot.modules.AbstractModule
import org.mockito.Mockito
import org.pircbotx.hooks.types.GenericMessageEvent
import java.util.*
import kotlin.test.Test

class AddonsTests {
    @Test
    fun `Duplicate commands are ignored`() {
        val addons = Addons(Properties())

        assertThat(addons.add(TrackingCommand("dup"))).isEqualTo(true)
        assertThat(addons.add(TrackingCommand("dup"))).isEqualTo(false)
        assertThat(addons.commands()).containsExactly("dup")
    }

    @Test
    fun `Duplicate modules are ignored`() {
        val addons = Addons(Properties())

        assertThat(addons.add(TrackingModule("dupmod"))).isEqualTo(true)
        assertThat(addons.add(TrackingModule("dupmod"))).isEqualTo(false)
        assertThat(addons.modules()).containsExactly("dupmod")
    }

    @Test
    fun `Module commands cannot duplicate existing commands`() {
        val addons = Addons(Properties())

        assertThat(addons.add(TrackingCommand("shared"))).isEqualTo(true)
        assertThat(addons.add(TrackingModule("mod", listOf("shared")))).isEqualTo(false)
        assertThat(addons.modules()).isEmpty()
    }

    @Test
    fun `Disabled commands are not initialized`() {
        val props = Properties().apply { put("disabled-commands", "disabled") }
        val addons = Addons(props)
        val command = TrackingCommand("disabled")

        assertThat(addons.add(command)).isEqualTo(false)
        assertThat(command.initialized).isEqualTo(false)
        assertThat(addons.disabledCommands()).contains("disabled")
    }

    @Test
    fun `Disabled modules are not initialized`() {
        val props = Properties().apply { put("disabled-modules", "disabledmod") }
        val addons = Addons(props)
        val module = TrackingModule("disabledmod")

        assertThat(addons.add(module)).isEqualTo(false)
        assertThat(module.initialized).isEqualTo(false)
        assertThat(addons.disabledModules()).contains("disabledmod")
    }

    @Test
    fun `Exact command match wins over prefix match`() {
        val addons = Addons(Properties())
        val exact = TrackingCommand("foo")
        val prefix = TrackingCommand("foobar")
        addons.add(exact)
        addons.add(prefix)
        val event = Mockito.mock(GenericMessageEvent::class.java)

        assertThat(addons.exec("#channel", "foo", "", event)).isEqualTo(true)
        assertThat(exact.executed).isEqualTo(true)
        assertThat(prefix.executed).isEqualTo(false)
    }

    @Test
    fun `Prefix match still works when no exact command exists`() {
        val addons = Addons(Properties())
        val prefix = TrackingCommand("foobar")
        addons.add(prefix)
        val event = Mockito.mock(GenericMessageEvent::class.java)

        assertThat(addons.exec("#channel", "foob", "", event)).isEqualTo(true)
        assertThat(prefix.executed).isEqualTo(true)
    }
}

private class TrackingCommand(override val name: String) : AbstractCommand() {
    override val isOpOnly = false
    override val isPublic = true
    override val isVisible = true

    var initialized = false
    var executed = false

    override fun initialize() {
        initialized = true
    }

    override fun commandResponse(channel: String, args: String, event: GenericMessageEvent) {
        executed = true
    }
}

private class TrackingModule(
    override val name: String,
    private val commandNames: List<String> = emptyList()
) : AbstractModule() {
    var initialized = false

    override fun initialize() {
        initialized = true
        if (commandNames.isNotEmpty()) {
            addCommand(*commandNames.toTypedArray())
        }
    }

    override fun commandResponse(channel: String, cmd: String, args: String, event: GenericMessageEvent) {
    }
}
