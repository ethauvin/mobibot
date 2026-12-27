/*
 * ModuleLoader.kt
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

import net.thauvin.erik.mobibot.Addons
import net.thauvin.erik.mobibot.PluginManager
import net.thauvin.erik.mobibot.social.SocialManager
import net.thauvin.erik.mobibot.social.SocialModule
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.File

/**
 * Discovers and registers modules through [ServiceLoader].
 *
 * Built-in modules are loaded from the application classpath. External modules are loaded from
 * `*.jar` files in the configured modules directory, each providing a
 * `META-INF/services/net.thauvin.erik.mobibot.modules.AbstractModule` descriptor.
 */
class ModuleLoader(
    private val addons: Addons,
    private val context: ModuleContext,
    private val pluginManager: PluginManager = PluginManager()
) {
    private val logger: Logger = LoggerFactory.getLogger(ModuleLoader::class.java)

    /**
     * Loads built-in modules and, when [modulesDir] is a directory, external modules from its JAR files.
     */
    fun load(modulesDir: File? = null): List<AbstractModule> {
        val loaded = mutableListOf<AbstractModule>()
        val loadedClasses = mutableSetOf<String>()

        pluginManager.loadBuiltIn(AbstractModule::class.java, "built-in module") {
            register(it, "built-in", loaded, loadedClasses)
        }

        if (modulesDir != null && modulesDir.isDirectory) {
            pluginManager.loadPlugins(AbstractModule::class.java, modulesDir, "external module") {
                register(it, "external", loaded, loadedClasses)
            }
        }

        return loaded
    }

    /**
     * Closes the class loaders created for external modules.
     */
    fun close() = pluginManager.close()

    private fun register(
        module: AbstractModule,
        source: String,
        loaded: MutableList<AbstractModule>,
        loadedClasses: MutableSet<String>
    ) {
        val className = module.javaClass.name
        if (!loadedClasses.add(className)) {
            logger.debug("Skipping duplicate {} module {}", source, className)
            return
        }

        try {
            if (module is SocialModule) {
                val socialManager = context.socialManager
                if (socialManager is SocialManager) {
                    socialManager.add(addons, context, module)
                } else {
                    logger.warn("Unable to register social module {}: unsupported social manager", className)
                }
            } else {
                addons.add(module, context)
            }
            logger.debug("Loaded {} module {} ({})", source, module.name, className)
            loaded.add(module)
        } catch (e: Exception) {
            logger.warn("Unable to register $source module $className: ${e.message}", e)
        }
    }
}
