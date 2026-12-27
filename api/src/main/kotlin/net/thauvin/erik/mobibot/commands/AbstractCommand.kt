/*
 * AbstractCommand.kt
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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings
import net.thauvin.erik.mobibot.ApiUtils.bot
import net.thauvin.erik.mobibot.ApiUtils.helpCmdSyntax
import net.thauvin.erik.mobibot.ApiUtils.isChannelOp
import net.thauvin.erik.mobibot.ApiUtils.sendMessage
import org.pircbotx.hooks.events.PrivateMessageEvent
import org.pircbotx.hooks.types.GenericMessageEvent

/**
 * Represents an abstract base class for implementing bot commands.
 *
 * A command is characterized by its name, visibility, access restrictions, and other properties. This class provides a
 * framework for handling command-specific responses and help information.
 */
abstract class AbstractCommand {
    abstract val name: String
    abstract val isOpOnly: Boolean
    abstract val isPublic: Boolean
    abstract val isVisible: Boolean

    private val _help: MutableList<String> = mutableListOf()
    val help: List<String>
        get() = _help.toList()

    private val properties: MutableMap<String, String> = mutableMapOf()

    private var _context: CommandContext? = null

    /**
     * The context provided when the command was initialized.
     */
    val context: CommandContext
        get() = _context ?: throw IllegalStateException("Command $name has not been initialized with a context.")

    /**
     * Initializes the command.
     *
     * Subclasses can override this to set up commands.
     */
    @SuppressFBWarnings("ACEM_ABSTRACT_CLASS_EMPTY_METHODS", justification = "Default no-op implementation")
    open fun initialize() {
    }

    /**
     * Initializes the command with the shared [CommandContext].
     */
    fun initialize(context: CommandContext) {
        attachContext(context)
        initialize()
    }

    /**
     * Attaches the shared [CommandContext] without running [initialize].
     */
    fun attachContext(context: CommandContext) {
        _context = context
    }

    open fun addHelp(vararg help: String) {
        _help.addAll(help)
    }

    abstract fun commandResponse(channel: String, args: String, event: GenericMessageEvent)

    open fun helpResponse(channel: String, topic: String, event: GenericMessageEvent): Boolean {
        if (!isOpOnly || event.isChannelOp(channel)) {
            for (h in _help) {
                event.sendMessage(helpCmdSyntax(h, event.bot().nick, event is PrivateMessageEvent || !isPublic))
            }
            return true
        }
        return false
    }

    open fun initProperties(vararg keys: String) {
        keys.forEach {
            properties[it] = ""
        }
    }

    open fun isEnabled(): Boolean {
        return true
    }

    open fun matches(message: String): Boolean {
        return false
    }

    open fun getProperty(key: String): String? {
        return properties[key]
    }

    open fun getProperties(): Map<String, String> {
        return properties.toMap()
    }

    open fun setProperty(key: String, value: String) {
        properties[key] = value
    }
}
