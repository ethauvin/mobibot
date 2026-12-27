/*
 * Modules.kt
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
import net.thauvin.erik.mobibot.AddonsApi
import net.thauvin.erik.mobibot.Utils.helpFormat
import net.thauvin.erik.mobibot.Utils.isChannelOp
import net.thauvin.erik.mobibot.Utils.sendList
import org.pircbotx.hooks.types.GenericMessageEvent

/**
 * List the enabled/disabled modules.
 */
class Modules() : AbstractCommand() {
    private var explicitAddons: AddonsApi? = null

    constructor(addons: Addons) : this() {
        explicitAddons = addons
    }

    private val addons: AddonsApi
        get() = explicitAddons ?: context.addons

    override val name = "modules"
    override val isOpOnly = true
    override val isPublic = false
    override val isVisible = true

    override fun initialize() {
        addHelp("To view a list of enabled/disabled modules:", helpFormat("%c $name"))
    }

    override fun commandResponse(channel: String, args: String, event: GenericMessageEvent) {
        if (event.isChannelOp(channel)) {
            val modules = addons.modules()
            if (modules.isEmpty()) {
                event.respondPrivateMessage("There are no enabled modules.")
            } else {
                event.respondPrivateMessage("The enabled modules are: ")
                event.sendList(modules, 7, isIndent = true)
            }
            val disabledModules = addons.disabledModules()
            if (disabledModules.isNotEmpty()) {
                event.respondPrivateMessage("The disabled modules are: ")
                event.sendList(disabledModules, 7, isIndent = true)
            }
        } else {
            helpResponse(channel, args, event)
        }
    }
}

