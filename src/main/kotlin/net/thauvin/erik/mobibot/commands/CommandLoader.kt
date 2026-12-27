/*
 * CommandLoader.kt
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

import net.thauvin.erik.mobibot.Addons
import net.thauvin.erik.mobibot.PluginManager
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.File

/**
 * Discovers and registers commands through [ServiceLoader].
 *
 * Built-in commands are loaded from the application classpath. External commands are loaded from
 * `*.jar` files in the configured commands directory, each providing a
 * `META-INF/services/net.thauvin.erik.mobibot.commands.AbstractCommand` descriptor.
 */
class CommandLoader(
    private val addons: Addons,
    private val context: CommandContext,
    private val pluginManager: PluginManager = PluginManager()
) {
    private val logger: Logger = LoggerFactory.getLogger(CommandLoader::class.java)

    /**
     * Loads built-in commands, core commands, and, when [commandsDir] is a directory, external commands
     * from its JAR files.
     */
    fun load(commandsDir: File? = null): List<AbstractCommand> {
        val loaded = mutableListOf<AbstractCommand>()
        val loadedClasses = mutableSetOf<String>()

        pluginManager.loadBuiltIn(AbstractCommand::class.java, "built-in command") {
            register(it, "built-in", loaded, loadedClasses)
        }

        context.coreCommands.forEach {
            register(it, "core", loaded, loadedClasses)
        }

        if (commandsDir != null && commandsDir.isDirectory) {
            pluginManager.loadPlugins(AbstractCommand::class.java, commandsDir, "external command") {
                register(it, "external", loaded, loadedClasses)
            }
        }

        return loaded
    }

    /**
     * Closes the class loaders created for external commands.
     */
    fun close() = pluginManager.close()

    private fun register(
        command: AbstractCommand,
        source: String,
        loaded: MutableList<AbstractCommand>,
        loadedClasses: MutableSet<String>
    ) {
        val className = command.javaClass.name
        if (!loadedClasses.add(className)) {
            logger.debug("Skipping duplicate {} command {}", source, className)
            return
        }

        try {
            addons.add(command, context)
            logger.debug("Loaded {} command {} ({})", source, command.name, className)
            loaded.add(command)
        } catch (e: Exception) {
            logger.warn("Unable to register $source command $className: ${e.message}", e)
        }
    }
}
