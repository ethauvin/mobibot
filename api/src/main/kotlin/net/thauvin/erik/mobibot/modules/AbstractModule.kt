/*
 * AbstractModule.kt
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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings
import net.thauvin.erik.mobibot.ApiUtils.bot
import net.thauvin.erik.mobibot.ApiUtils.helpCmdSyntax
import net.thauvin.erik.mobibot.ApiUtils.sendMessage
import org.pircbotx.hooks.events.PrivateMessageEvent
import org.pircbotx.hooks.types.GenericMessageEvent

/**
 * Represents an abstract module, which can be extended to implement specific functionality.
 *
 * This class provides a foundation for creating modules with configurable properties, commands, and help features.
 */
abstract class AbstractModule {
    /**
     * The module name.
     */
    abstract val name: String

    private var _context: ModuleContext? = null

    /**
     * The context provided when the module was initialized.
     */
    val context: ModuleContext
        get() = _context ?: throw IllegalStateException("Module $name has not been initialized with a context.")

    /**
     * Initializes the module.
     *
     * Subclasses can override this to set up commands, help, and required properties.
     */
    @SuppressFBWarnings("ACEM_ABSTRACT_CLASS_EMPTY_METHODS", justification = "Default no-op implementation")
    open fun initialize() {
    }

    /**
     * Initializes the module with the shared [ModuleContext].
     */
    fun initialize(context: ModuleContext) {
        attachContext(context)
        initialize()
    }

    /**
     * Attaches the shared [ModuleContext] without running [initialize].
     */
    fun attachContext(context: ModuleContext) {
        _context = context
    }

    /**
     * The module's commands, if any.
     */
    private val _commands: MutableList<String> = mutableListOf()
    val commands: List<String>
        get() = _commands.toList()

    private val _help: MutableList<String> = mutableListOf()

    private val _properties: MutableMap<String, String> = mutableMapOf()

    /**
     * The module's properties (immutable).
     */
    val properties: Map<String, String>
        get() = _properties.toMap()

    /**
     * Responds to a command.
     */
    abstract fun commandResponse(channel: String, cmd: String, args: String, event: GenericMessageEvent)

    /**
     * Returns the module's property keys.
     */
    val propertyKeys: Set<String> by lazy { _properties.keys.toSet() }

    /**
     * Retrieves the value associated with the specified key from the properties.
     */
    fun getProperty(key: String): String? {
        return _properties[key]
    }

    /**
     * Retrieves the value associated with the specified key from the properties.
     * If the key does not exist, the default value is returned.
     */
    fun getPropertyOrDefault(key: String, defaultValue: String): String {
        return _properties.getOrDefault(key, defaultValue)
    }

    /**
     * Returns `true` if the module has properties.
     */
    fun hasProperties(): Boolean {
        return _properties.isNotEmpty()
    }

    /**
     * Adds a command to the module.
     */
    protected fun addCommand(vararg command: String) {
        _commands.addAll(command)
    }

    /**
     * Adds a help entry to the module.
     */
    protected fun addHelp(vararg help: String) {
        _help.addAll(help)
    }

    /**
     * Lines rendered by [helpResponse]. Override to compute at call time.
     */
    protected open fun helpLines(): List<String> = _help

    /**
     * Responds with the module's help.
     */
    open fun helpResponse(event: GenericMessageEvent): Boolean {
        val lines = helpLines()
        if (lines.isEmpty()) return false
        for (h in lines) {
            event.sendMessage(
                helpCmdSyntax(h, event.bot().nick, isPrivateMsgEnabled && event is PrivateMessageEvent)
            )
        }
        return true
    }

    /**
     * Initializes the properties.
     *
     * Each argument is either a bare key (default value `""`) or a key paired with
     * its default value, e.g. `initProperties("host", "port" to "6667")`.
     */
    fun initProperties(vararg keys: Any) {
        for (key in keys) {
            when (key) {
                is String -> _properties[key] = ""
                is Pair<*, *> -> {
                    val k = key.first as? String ?: continue

                    @Suppress("UNCHECKED_CAST")
                    val v = (key as Pair<String, String?>).second ?: ""
                    if (k.isNotBlank()) _properties[k] = v
                }
            }
        }
    }

    /**
     * Returns `true` if the module is enabled.
     */
    val isEnabled: Boolean
        get() = if (hasProperties()) {
            isValidProperties
        } else {
            true
        }

    /**
     * Returns `true` if the module responds to private messages.
     */
    open val isPrivateMsgEnabled: Boolean = false

    /**
     * Ensures that all properties have values.
     */
    open val isValidProperties: Boolean
        get() {
            return _properties.values.all { it.isNotBlank() }
        }

    /**
     * Sets a property key and value.
     */
    fun setProperty(key: String, value: String) {
        if (key.isNotBlank()) {
            _properties[key] = value
        }
    }
}
