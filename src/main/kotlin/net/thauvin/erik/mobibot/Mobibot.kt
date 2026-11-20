/*
 * Mobibot.kt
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

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings
import kotlinx.cli.ArgParser
import kotlinx.cli.ArgType
import kotlinx.cli.default
import net.thauvin.erik.mobibot.Utils.appendIfMissing
import net.thauvin.erik.mobibot.Utils.bot
import net.thauvin.erik.mobibot.Utils.capitalize
import net.thauvin.erik.mobibot.Utils.getIntProperty
import net.thauvin.erik.mobibot.Utils.helpCmdSyntax
import net.thauvin.erik.mobibot.Utils.helpFormat
import net.thauvin.erik.mobibot.Utils.isChannelOp
import net.thauvin.erik.mobibot.Utils.lastOrEmpty
import net.thauvin.erik.mobibot.Utils.sendList
import net.thauvin.erik.mobibot.Utils.sendMessage
import net.thauvin.erik.mobibot.Utils.toIsoLocalDate
import net.thauvin.erik.mobibot.commands.*
import net.thauvin.erik.mobibot.commands.Recap.Companion.storeRecap
import net.thauvin.erik.mobibot.commands.links.*
import net.thauvin.erik.mobibot.commands.seen.Seen
import net.thauvin.erik.mobibot.commands.tell.Tell
import net.thauvin.erik.mobibot.modules.*
import org.pircbotx.Configuration
import org.pircbotx.PircBotX
import org.pircbotx.cap.SASLCapHandler
import org.pircbotx.hooks.ListenerAdapter
import org.pircbotx.hooks.events.*
import org.pircbotx.hooks.types.GenericMessageEvent
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern
import kotlin.system.exitProcess

@SuppressFBWarnings(
    "EXS_EXCEPTION_SOFTENING_NO_CONSTRAINTS", "LEST_LOST_EXCEPTION_STACK_TRACE",
    "CLI_CONSTANT_LIST_INDEX"
)
class Mobibot(nickname: String, val channel: String, logsDirPath: String, p: Properties) : ListenerAdapter() {
    // The bot configuration.
    private val config: Configuration

    // Commands and Modules
    private val addons: Addons

    // Seen command
    private val seen: Seen

    // Tell command
    private val tell: Tell

    /** Logger. */
    val logger: Logger = LoggerFactory.getLogger(Mobibot::class.java)

    companion object {
        private const val SHUTDOWN_WAIT_SECONDS = 10L

        private val socialShutdownLatch = CountDownLatch(1)
        private val socialShutdownStarted = AtomicBoolean(false)

        private fun shutdownSocial(logger: Logger) {
            if (socialShutdownStarted.compareAndSet(false, true)) {
                Thread({
                    try {
                        runCatching {
                            LinksManager.socialManager.shutdown()
                        }.onFailure {
                            logger.warn("Unable to shut down social modules", it)
                        }
                    } finally {
                        socialShutdownLatch.countDown()
                    }
                }, "social-shutdown").apply {
                    isDaemon = true
                    start()
                }
            }

            val completed = try {
                socialShutdownLatch.await(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                logger.warn("Interrupted while waiting for social modules to shut down")
                return
            }
            if (!completed) {
                logger.warn(
                    "Timed out after {}s waiting for social modules to shut down",
                    SHUTDOWN_WAIT_SECONDS
                )
            }
        }

        @JvmStatic
        @Throws(Exception::class)
        fun main(args: Array<String>) {
            // Set up the command line options
            val parser = ArgParser(Constants.CLI_CMD)
            val debug by parser.option(
                ArgType.Boolean,
                Constants.DEBUG_ARG,
                Constants.DEBUG_ARG[0].toString(),
                "Print debug & logging data directly to the console"
            ).default(false)
            val property by parser.option(
                ArgType.String,
                Constants.PROPS_ARG,
                Constants.PROPS_ARG[0].toString(),
                "Use alternate properties file"
            ).default("./${ReleaseInfo.PROJECT}.properties")
            val version by parser.option(
                ArgType.Boolean,
                Constants.VERSION_ARG,
                Constants.VERSION_ARG[0].toString(),
                "Print version info"
            ).default(false)

            // Parse the command line
            parser.parse(args)

            if (version) {
                // Output the version
                println(
                    "${ReleaseInfo.PROJECT.capitalize()} ${ReleaseInfo.VERSION}" +
                            " (${ReleaseInfo.BUILD_DATE.toIsoLocalDate()})"
                )
                println(ReleaseInfo.WEBSITE)
            } else {
                // Load the properties
                val p = Properties()
                try {
                    Files.newInputStream(
                        Paths.get(property)
                    ).use { fis ->
                        p.load(fis)
                    }
                } catch (_: NoSuchFileException) {
                    System.err.println("Unable to find properties file.")
                    exitProcess(1)
                } catch (e: IOException) {
                    System.err.println("Unable to open properties file: ${e.localizedMessage}")
                    exitProcess(1)
                }
                val nickname = p.getProperty("nick", Mobibot::class.java.name.lowercase())
                val channel: String? = p.getProperty("channel")
                if (channel.isNullOrBlank()) {
                    System.err.println("Missing or blank 'channel' property in the properties file.")
                    exitProcess(1)
                }
                val logsDir = p.getProperty("logs", ".").appendIfMissing(File.separatorChar)

                // Redirect stdout and stderr
                if (!debug) {
                    try {
                        val stdout = PrintStream(
                            BufferedOutputStream(
                                Files.newOutputStream(
                                    Paths.get(
                                        logsDir,
                                        channel.substring(1) + '.' + Utils.today() + ".log"
                                    ),
                                    StandardOpenOption.CREATE,
                                    StandardOpenOption.APPEND
                                )
                            ), true
                        )

                        System.setOut(stdout)
                    } catch (e: IOException) {
                        System.err.println("Unable to open output (stdout) log file: ${e.localizedMessage}")
                        exitProcess(1)
                    }
                    try {
                        val stderr = PrintStream(
                            BufferedOutputStream(
                                Files.newOutputStream(
                                    Paths.get(logsDir, "$nickname.err"),
                                    StandardOpenOption.CREATE,
                                    StandardOpenOption.APPEND
                                )
                            ), true
                        )
                        System.setErr(stderr)
                    } catch (e: IOException) {
                        System.err.println("Unable to open error (stderr) log file: ${e.localizedMessage}")
                        exitProcess(1)
                    }
                }

                Runtime.getRuntime().addShutdownHook(Thread {
                    shutdownSocial(LoggerFactory.getLogger(Mobibot::class.java))
                })

                // Start the bot
                Mobibot(nickname, channel, logsDir, p).connect()
            }
        }
    }

    /**
     * Initialize the bot.
     */
    init {
        val ircServer = p.getProperty("server", Constants.DEFAULT_SERVER)
        config = Configuration.Builder().apply {
            name = nickname
            login = p.getProperty("login", nickname)
            realName = p.getProperty("realname", nickname)
            addServer(
                ircServer,
                p.getIntProperty("port", Constants.DEFAULT_PORT)
            )
            addAutoJoinChannel(channel)
            addListener(this@Mobibot)
            version = "${ReleaseInfo.PROJECT} ${ReleaseInfo.VERSION}"
            isAutoNickChange = true
            val identPwd = p.getProperty("ident")
            if (!identPwd.isNullOrBlank()) {
                nickservPassword = identPwd
                addCapHandler(SASLCapHandler(nickname, identPwd))
            }
            val identNick = p.getProperty("ident-nick")
            if (!identNick.isNullOrBlank()) {
                nickservNick = identNick
            }

            val identMsg = p.getProperty("ident-msg")
            if (!identMsg.isNullOrBlank()) {
                nickservCustomMessage = identMsg
            }
            isAutoReconnect = true

            //socketConnectTimeout = Constants.CONNECT_TIMEOUT
            //socketTimeout = Constants.CONNECT_TIMEOUT
            //messageDelay = StaticDelay(500)
        }.buildConfiguration()

        // Load the current entries
        with(LinksManager) {
            entries.channel = channel
            entries.ircServer = ircServer
            entries.logsDir = logsDirPath
            entries.backlogs = p.getProperty("backlogs", "")
            entries.load()

            // Set up pinboard
            pinboard.setApiToken(p.getProperty("pinboard-api-token", ""))
        }

        addons = Addons(p)

        // Load the commands
        addons.add(ChannelFeed(channel.removePrefix("#")))
        addons.add(Comment())
        addons.add(Cycle())
        addons.add(Die())
        addons.add(Ignore())
        addons.add(LinksManager())
        addons.add(Me())
        addons.add(Modules(addons))
        addons.add(Msg())
        addons.add(Nick())
        addons.add(Posting())
        addons.add(Recap())
        addons.add(Say())

        // Seen command
        seen = Seen("${logsDirPath}${nickname}-seen.ser")
        addons.add(seen)

        addons.add(Tags())

        // Tell command
        tell = Tell("${logsDirPath}${nickname}.ser")
        addons.add(tell)

        addons.add(Users())
        addons.add(Versions())
        addons.add(View())

        // Load social modules
        LinksManager.socialManager.add(addons, Mastodon())

        // Load the modules
        addons.add(Calc())
        addons.add(ChatGpt2())
        addons.add(CryptoPrices())
        addons.add(CurrencyConverter2())
        addons.add(Dice())
        addons.add(Gemini2())
        addons.add(GoogleSearch())
        addons.add(Info(tell, seen))
        addons.add(Joke())
        addons.add(Lookup())
        addons.add(Ping())
        addons.add(RockPaperScissors())
        addons.add(StockQuote2())
        addons.add(War())
        addons.add(Weather2())
        addons.add(WolframAlpha())
        addons.add(WorldTime())

        // Sort the addons
        addons.sort()
    }

    /**
     * Connects to the server and joins the channel.
     */
    fun connect() {
        try {
            PircBotX(config).startBot()
        } finally {
            shutdownSocial(logger)
        }
    }

    /**
     * Responds with the default help.
     */
    private fun helpDefault(event: GenericMessageEvent) {
        event.sendMessage("Type a URL on $channel to post it.")
        event.sendMessage("For more information on a specific command, type:")
        event.sendMessage(
            helpFormat(
                helpCmdSyntax("%c ${Constants.HELP_CMD} <command>", event.bot().nick, event is PrivateMessageEvent)
            )
        )
        event.sendMessage("The commands are:")
        event.sendList(addons.commands(), 8, isBold = true, isIndent = true)
        if (event.isChannelOp(channel)) {
            if (addons.disabledCommands().isNotEmpty()) {
                event.sendMessage("The disabled commands are:")
                event.sendList(addons.disabledCommands(), 8, isBold = false, isIndent = true)
            }
            event.sendMessage("The op commands are:")
            event.sendList(addons.ops(), 8, isBold = true, isIndent = true)
        }
    }

    /**
     * Responds with the default, commands or modules help.
     */
    private fun helpResponse(event: GenericMessageEvent, topic: String) {
        if (topic.isBlank() || !addons.help(channel, topic.lowercase().trim(), event)) {
            helpDefault(event)
        }
    }

    override fun onAction(event: ActionEvent?) {
        event?.channel?.let {
            if (channel == it.name) {
                event.user?.let { user ->
                    storeRecap(user.nick, event.action, true)
                }
            }
        }
    }

    override fun onDisconnect(event: DisconnectEvent?) {
        event?.let {
            event.userChannelDaoSnapshot
                ?.let { snapshot -> runCatching { snapshot.getChannel(channel).users }.getOrNull() }
                ?.let { users -> seen.add(users) }

            runCatching {
                val bot = event.getBot<PircBotX>()
                val host = bot.serverHostname.orEmpty().ifBlank {
                    config.servers.firstOrNull()?.hostname.orEmpty()
                }
                LinksManager.socialManager.notification("${bot.nick} disconnected from $host")
            }.onFailure {
                logger.warn("Unable to send disconnect notification", it)
            }
        }
    }

    override fun onPrivateMessage(event: PrivateMessageEvent?) {
        event?.user?.let { user ->
            logger.atTrace().log("<<< ${user.nick}: ${event.message}")
            val cmds = event.message.trim().split(" ".toRegex(), 2)
            val cmd = cmds[0].lowercase()
            val args = cmds.lastOrEmpty().trim()
            if (cmd.startsWith(Constants.HELP_CMD)) { // help
                helpResponse(event, args)
            } else if (!addons.exec(channel, cmd, args, event)) { // Execute command or module
                helpDefault(event)
            }
        }
    }

    override fun onJoin(event: JoinEvent?) {
        event?.user?.let { user ->
            with(event.getBot<PircBotX>()) {
                if (user.nick == nick) {
                    seen.add(userChannelDao.getChannel(channel).users)
                    runCatching {
                        LinksManager.socialManager.notification(
                            "$nick has joined ${event.channel.name} on $serverHostname"
                        )
                    }.onFailure {
                        logger.warn("Unable to send join notification", it)
                    }
                } else {
                    tell.send(event)
                    seen.add(user.nick)
                }
            }
        }
    }

    override fun onMessage(event: MessageEvent?) {
        event?.user?.let { user ->
            logger.atTrace().log(">>> ${user.nick}: ${event.message}")
            tell.send(event)
            if (event.message.matches("(?i)${Pattern.quote(event.bot().nick)}:.*".toRegex())) { // mobibot: <command>
                val cmds = event.message.substring(event.bot().nick.length + 1).trim().split(" ".toRegex(), 2)
                val cmd = cmds[0].lowercase()
                val args = cmds.lastOrEmpty().trim()
                if (cmd.startsWith(Constants.HELP_CMD)) { // mobibot: help
                    helpResponse(event, args)
                } else {
                    // Execute module or command
                    addons.exec(channel, cmd, args, event)
                }
            } else {
                addons.match(channel, event) // Links, e.g.: https://www.example.com/ or L1: , etc.
            }
            storeRecap(user.nick, event.message, false)
            seen.add(user.nick)
        }
    }

    override fun onNickChange(event: NickChangeEvent?) {
        event?.let {
            tell.send(event)
            if (!it.oldNick.equals(it.newNick, true)) {
                seen.add(it.oldNick)
            }
            seen.add(it.newNick)
        }
    }

    override fun onPart(event: PartEvent?) {
        event?.user?.let { user ->
            with(event.getBot<PircBotX>()) {
                if (user.nick == nick) {
                    event.userChannelDaoSnapshot
                        ?.let { snapshot -> runCatching { snapshot.getChannel(channel).users }.getOrNull() }
                        ?.let { users -> seen.add(users) }
                    runCatching {
                        LinksManager.socialManager.notification(
                            "$nick has left ${event.channel.name} on $serverHostname"
                        )
                    }.onFailure {
                        logger.warn("Unable to send part notification", it)
                    }
                } else {
                    seen.add(user.nick)
                }
            }
        }
    }

    override fun onQuit(event: QuitEvent?) {
        event?.user?.let { user ->
            seen.add(user.nick)
        }
    }
}
