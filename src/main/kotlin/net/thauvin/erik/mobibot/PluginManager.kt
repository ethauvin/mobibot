/*
 * PluginManager.kt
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

import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.net.URL
import java.net.URLClassLoader
import java.util.*
import java.util.jar.JarFile

/**
 * Loads service providers from the application classpath and external plugin JARs.
 *
 * A single instance can be shared by the command and module loaders so plugin JARs are loaded
 * by one class loader per directory.
 */
class PluginManager {
    private val logger: Logger = LoggerFactory.getLogger(PluginManager::class.java)
    private val pluginClassLoaders = mutableMapOf<String, PluginClassLoader>()

    fun <T : Any> loadBuiltIn(serviceType: Class<T>, source: String, onProvider: (T) -> Unit) {
        load(ServiceLoader.load(serviceType, serviceType.classLoader), source, onProvider)
    }

    fun <T : Any> loadPlugins(
        serviceType: Class<T>,
        dir: File,
        source: String,
        onProvider: (T) -> Unit
    ) {
        val jars = dir.listFiles { file -> file.isFile && file.name.endsWith(".jar", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?: return
        if (jars.isEmpty()) {
            return
        }

        val validJars = jars.filter { validatePluginJar(it, source) }
        if (validJars.isEmpty()) {
            return
        }

        val key = dir.canonicalPath
        val classLoader = pluginClassLoaders.getOrPut(key) {
            logger.info("Loading {} from {} JAR(s) in {}", source, validJars.size, dir)
            PluginClassLoader(validJars.map { it.toURI().toURL() }.toTypedArray(), serviceType.classLoader)
        }
        classLoader.addServiceType(serviceType)
        load(ServiceLoader.load(serviceType, classLoader), source, onProvider)
    }

    fun close() {
        pluginClassLoaders.values.forEach {
            try {
                it.close()
            } catch (_: IOException) {
                // Ignore close failures during shutdown
            }
        }
        pluginClassLoaders.clear()
    }

    private fun validatePluginJar(jar: File, source: String): Boolean {
        return try {
            JarFile(jar).use { jarFile ->
                val entry = jarFile.getJarEntry(PLUGIN_DESCRIPTOR)
                if (entry == null) {
                    logger.warn("{} {} has no {} descriptor; loading anyway", source, jar.name, PLUGIN_DESCRIPTOR)
                    return true
                }

                val props = Properties()
                jarFile.getInputStream(entry).use { props.load(it) }
                val apiVersion = props.getProperty("api-version", props.getProperty("required-api-version", "")).trim()
                if (apiVersion.isNotEmpty() && apiVersion != Constants.PLUGIN_API_VERSION) {
                    logger.error(
                        "{} {} requires plugin API version {} but {} is supported; skipping",
                        source, jar.name, apiVersion, Constants.PLUGIN_API_VERSION
                    )
                    return false
                }

                logger.info(
                    "Loading {} {} version {} (plugin API {})",
                    source,
                    props.getProperty("name", jar.name),
                    props.getProperty("version", "unknown"),
                    apiVersion.ifEmpty { "unspecified" }
                )
                true
            }
        } catch (e: IOException) {
            logger.warn("Unable to read $source ${jar.name}: ${e.message}; skipping", e)
            false
        }
    }

    private fun <T : Any> load(serviceLoader: ServiceLoader<T>, source: String, onProvider: (T) -> Unit) {
        val iterator = serviceLoader.iterator()
        while (true) {
            val hasNext = try {
                iterator.hasNext()
            } catch (e: ServiceConfigurationError) {
                logger.warn("Unable to read $source configuration: ${e.message}", e)
                break
            }
            if (!hasNext) {
                break
            }

            val provider = try {
                iterator.next()
            } catch (e: ServiceConfigurationError) {
                logger.warn("Unable to load $source: ${e.message}", e)
                continue
            }

            logger.debug("Loaded {} provider {}", source, provider.javaClass.name)
            onProvider(provider)
        }
    }

    private class PluginClassLoader(urls: Array<URL>, parent: ClassLoader) : URLClassLoader(urls, parent) {
        private val serviceTypes = mutableSetOf<String>()

        fun addServiceType(serviceType: Class<*>) {
            serviceTypes.add(serviceType.name)
        }

        override fun getResources(name: String): Enumeration<URL> {
            if (name.startsWith("META-INF/services/") && name.removePrefix("META-INF/services/") in serviceTypes) {
                return findResources(name)
            }
            return super.getResources(name)
        }
    }

    companion object {
        const val PLUGIN_DESCRIPTOR = "META-INF/mobibot-plugin.properties"
    }
}
