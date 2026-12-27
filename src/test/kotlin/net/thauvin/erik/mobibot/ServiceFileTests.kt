/*
 * ServiceFileTests.kt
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
import assertk.assertions.containsExactlyInAnyOrder
import assertk.assertions.isEqualTo
import net.thauvin.erik.mobibot.commands.AbstractCommand
import net.thauvin.erik.mobibot.commands.seen.Seen
import net.thauvin.erik.mobibot.commands.tell.Tell
import net.thauvin.erik.mobibot.modules.AbstractModule
import java.io.File
import java.lang.reflect.Modifier
import java.nio.file.Files
import kotlin.test.Test

class ServiceFileTests {
    private fun serviceProviders(serviceType: Class<*>): Set<String> {
        val resource = "META-INF/services/${serviceType.name}"
        val stream = serviceType.classLoader.getResourceAsStream(resource)
            ?: error("Missing service descriptor: $resource")
        return stream.bufferedReader().useLines { lines ->
            lines.map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .toSet()
        }
    }

    private fun concreteSubclasses(base: Class<*>): Set<String> {
        val location = File(base.protectionDomain.codeSource.location.toURI())
        check(location.isDirectory) { "Expected ${base.name} classes in a directory, got $location" }
        val root = location.toPath()
        val classes = mutableSetOf<String>()
        Files.walk(root).use { paths ->
            paths.filter { it.toString().endsWith(".class") }
                .forEach { path ->
                    val relative = root.relativize(path).toString()
                    val className = relative.removeSuffix(".class")
                        .replace(File.separatorChar, '.')
                    if (className != "module-info" && !className.endsWith("package-info")) {
                        val clazz = Class.forName(className, false, base.classLoader)
                        if (base.isAssignableFrom(clazz) &&
                            !clazz.isInterface &&
                            !Modifier.isAbstract(clazz.modifiers)
                        ) {
                            classes.add(clazz.name)
                        }
                    }
                }
        }
        return classes
    }

    @Test
    fun `All concrete modules are listed in the module service descriptor`() {
        val providers = serviceProviders(AbstractModule::class.java)
        val subclasses = concreteSubclasses(AbstractModule::class.java)

        assertThat(providers).containsExactlyInAnyOrder(*subclasses.toTypedArray())
    }

    @Test
    fun `All concrete commands except core commands are listed in the command service descriptor`() {
        val providers = serviceProviders(AbstractCommand::class.java)
        val coreCommands = setOf(Seen::class.java.name, Tell::class.java.name)
        val expected = concreteSubclasses(AbstractCommand::class.java) - coreCommands

        assertThat(providers).containsExactlyInAnyOrder(*expected.toTypedArray())
    }

    @Test
    fun `Service descriptors only list concrete provider classes`() {
        listOf(AbstractModule::class.java, AbstractCommand::class.java).forEach { serviceType ->
            serviceProviders(serviceType).forEach { provider ->
                val clazz = Class.forName(provider, false, serviceType.classLoader)
                assertThat(serviceType.isAssignableFrom(clazz), "$provider assignable").isEqualTo(true)
                assertThat(Modifier.isAbstract(clazz.modifiers), "$provider concrete").isEqualTo(false)
            }
        }
    }
}
