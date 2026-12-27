/*
 * Joke2.kt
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

import net.thauvin.erik.mobibot.BotColor
import net.thauvin.erik.mobibot.Utils.bot
import net.thauvin.erik.mobibot.Utils.colorize
import net.thauvin.erik.mobibot.Utils.helpFormat
import net.thauvin.erik.mobibot.msg.Message
import net.thauvin.erik.mobibot.msg.PublicMessage
import org.json.JSONException
import org.json.JSONObject
import org.pircbotx.hooks.types.GenericMessageEvent
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/**
 * Displays jokes from [icanhazdadjoke.com](https://icanhazdadjoke.com/).
 */
class Joke2 : AbstractModule() {
    private val logger: Logger = LoggerFactory.getLogger(Joke2::class.java)

    override val name = "Joke"

    companion object {
        // Joke command
        private const val JOKE_CMD = "joke"
        private const val JOKE_API_URL = "https://icanhazdadjoke.com/"
        private const val USER_AGENT = "mobibot (https://github.com/ethauvin/mobibot)"

        /**
         * Retrieves a random joke.
         */
        @JvmStatic
        @Throws(ModuleException::class)
        fun randomJoke(): List<Message> {
            return try {
                val connection = URI(JOKE_API_URL).toURL().openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", USER_AGENT)
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 10_000

                    val status = connection.responseCode
                    if (status != HttpURLConnection.HTTP_OK) {
                        throw ModuleException(
                            "randomJoke(): HTTP: $status",
                            "An HTTP error ($status) has occurred retrieving a random joke."
                        )
                    }

                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val joke = JSONObject(body).getString("joke")
                    listOf(PublicMessage(joke, BotColor.CYAN))
                } finally {
                    connection.disconnect()
                }
            } catch (e: IOException) {
                throw ModuleException("randomJoke(): IOE", "An IO error has occurred retrieving a random joke.", e)
            } catch (e: JSONException) {
                throw ModuleException("randomJoke(): JSON", "A parsing error has occurred retrieving a random joke.", e)
            }
        }
    }

    override fun initialize() {
        addCommand(JOKE_CMD)
        addHelp(
            "To display a random joke:",
            helpFormat("%c $JOKE_CMD")
        )
    }

    /**
     * Returns a random joke from [icanhazdadjoke.com](https://icanhazdadjoke.com/).
     */
    override fun commandResponse(channel: String, cmd: String, args: String, event: GenericMessageEvent) {
        try {
            randomJoke().forEach {
                event.bot().sendIRC().notice(channel, it.msg.colorize(it.color))
            }
        } catch (e: ModuleException) {
            if (logger.isWarnEnabled) logger.warn(e.debugMessage, e)
            e.message?.let {
                event.respond(it)
            }
        }
    }
}
