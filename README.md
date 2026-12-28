# mobibot

[![License (3-Clause BSD)](https://img.shields.io/badge/license-BSD%203--Clause-blue.svg)](https://opensource.org/licenses/BSD-3-Clause)
[![Kotlin](https://img.shields.io/badge/kotlin-2.5.0-7f52ff.svg)](https://kotlinlang.org)
[![bld](https://img.shields.io/badge/3.0.1-FA9052?label=bld&labelColor=2392FF)](https://rife2.com/bld)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=ethauvin_mobibot&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=ethauvin_mobibot)
[![GitHub CI](https://github.com/ethauvin/mobibot/actions/workflows/bld.yml/badge.svg)](https://github.com/ethauvin/mobibot/actions/workflows/bld.yml)
[![CircleCI](https://circleci.com/gh/ethauvin/mobibot/tree/master.svg?style=shield)](https://circleci.com/gh/ethauvin/mobibot/tree/master)

**mobibot** is the [#mobitopia](https://www.mobitopia.org/) IRC channel bot written in Kotlin. It captures URLs posted on the channel, publishes them to an RSS feed and Pinboard, and provides a collection of chat commands and modules.

For the full feature list, see the [mobibot website](https://mobitopia.org/mobibot/).

## Contents

- [Quick Start](#quick-start)
- [Configuration](#configuration)
- [Commands and Modules](#commands-and-modules)
- [Dynamic Modules and Commands](#dynamic-modules-and-commands)
- [Development](#development)
- [Deployment](#deployment)
- [Troubleshooting](#troubleshooting)
- [Contributing and License](#contributing-and-license)

## Quick Start

### Prerequisites

- Java 21 (the build targets `javaRelease = 21`)
- The bundled `bld` wrapper (`./bld`), which downloads the build tool and dependencies

### Build and Run

```console
# clone with git or download the ZIP
git clone https://github.com/ethauvin/mobibot.git

cd mobibot

# build the JAR and prepare the deploy directory
./bld jar deploy

cd deploy

# configure the properties
vi *.properties *.xml

# show command-line help
java -jar mobibot.jar -h

# launch
/usr/bin/nohup java -jar mobibot.jar &
```

The bot reads `./mobibot.properties` by default. Use `-p` / `--properties` to point at a different file:

```console
java -jar mobibot.jar -p /path/to/mobibot.properties
```

Other command-line options:

| Option                      | Description                                 |
|-----------------------------|---------------------------------------------|
| `-p`, `--properties <file>` | Use an alternate properties file            |
| `-d`, `--debug`             | Print debug and logging data to the console |
| `-v`, `--version`           | Print version information                   |
| `-h`, `--help`              | Print usage information                     |

## Configuration

The canonical configuration template is [properties/mobibot.properties](properties/mobibot.properties). Copy it to `mobibot.properties` in the deploy directory and edit it for your environment.

### Core Properties

| Property             | Default / Example                       | Description                                    |
|----------------------|-----------------------------------------|------------------------------------------------|
| `channel`            | `#mobitopia`                            | IRC channel to join (required)                 |
| `server`             | `irc.libera.chat`                       | IRC server hostname                            |
| `port`               | `6667`                                  | IRC server port                                |
| `nick`               | `mobibot`                               | Bot nickname                                   |
| `login`              | value of `nick`                         | IRC login name                                 |
| `realname`           | value of `nick`                         | IRC real name                                  |
| `ident`              | —                                       | NickServ password, if required                 |
| `ident-nick`         | —                                       | NickServ nickname, if different                |
| `ident-msg`          | —                                       | Custom NickServ identify message               |
| `logs`               | `./logs`                                | Directory for logs and serialized state        |
| `feed`               | `http://www.mobitopia.org/rss.xml`      | RSS feed URL for the channel                   |
| `backlogs`           | `http://www.mobitopia.org/mobibot/logs` | Backlog URL                                    |
| `ignore`             | `chanserv,nickserv`                     | Comma/space-separated nicknames to ignore      |
| `tags`               | `mobile mobitopia`                      | Default tags for posted links                  |
| `tags-keywords`      | `android ios apple google`              | Keywords that add tags to link titles          |
| `tell-max-days`      | `5`                                     | Days to keep queued `tell` messages            |
| `tell-max-size`      | `50`                                    | Maximum queued `tell` messages                 |
| `disabled-commands`  | —                                       | Comma/space-separated command names to disable |
| `disabled-modules`   | `mastodon`                              | Comma/space-separated module names to disable  |
| `commands-dir`       | `./commands`                            | Directory containing external command JARs     |
| `modules-dir`        | `./modules`                             | Directory containing external module JARs      |
| `pinboard-api-token` | —                                       | Pinboard API token (`user:TOKEN`)              |

### Module API Keys

Modules that call external services are disabled automatically when their required properties are blank.

| Module       | Properties                                                                            |
|--------------|---------------------------------------------------------------------------------------|
| Weather      | `owm-api-key`                                                                         |
| StockQuote   | `finnhub-api-key`                                                                     |
| WolframAlpha | `wolfram-appid`, `wolfram-units`                                                      |
| GoogleSearch | `google-api-key`, `google-cse-cx`, `google-help-prompt`                               |
| ChatGPT      | `chatgpt-api-key`, `chatgpt-model-name`, `chatgpt-max-tokens`                         |
| Gemini       | `gemini-api-key`, `gemini-model-name`, `gemini-max-tokens`                            |
| Mastodon     | `mastodon-access-token`, `mastodon-instance`, `mastodon-handle`, `mastodon-auto-post` |

`local.properties` is used by the test suite for API keys and is gitignored.

## Commands and Modules

mobibot ships with built-in commands and modules. Type `mobibot: help` in the channel or `/msg mobibot help` for the command list.

### Core Commands

| Command                                    | Example                      | Description                           |
|--------------------------------------------|------------------------------|---------------------------------------|
| `help`                                     | `mobibot: help`              | Show available commands and help      |
| `view`                                     | `mobibot: view`              | Show the latest channel entries       |
| `comment`                                  | `mobibot: comment 1:...`     | Add or edit a comment on an entry     |
| `tags`                                     | `mobibot: tags 1:+tag`       | Add or remove tags on an entry        |
| `posting`                                  | `mobibot: posting`           | Show posting information              |
| `recap`                                    | `/msg mobibot recap`         | Show the last public channel messages |
| `seen`                                     | `/msg mobibot seen nickname` | Show when a nickname was last seen    |
| `tell`                                     | `mobibot: tell nick message` | Queue a message for a nickname        |
| `users`                                    | `/msg mobibot users`         | List users on the channel             |
| `info`                                     | `mobibot: info`              | Show bot and channel statistics       |
| `modules`                                  | `/msg mobibot modules`       | List enabled and disabled modules     |
| `versions`                                 | `/msg mobibot versions`      | Show version information              |
| `ignore`                                   | `mobibot: ignore`            | Manage ignored nicknames              |
| `me`, `msg`, `nick`, `say`, `die`, `cycle` | —                            | Operator/utility commands             |

### Built-in Modules

| Module            | Commands                    | Example                                             |
|-------------------|-----------------------------|-----------------------------------------------------|
| Calc              | `calc`                      | `mobibot: calc (floor(sqrt(3)) + π) * 3^2`          |
| ChatGPT           | `chatgpt`                   | `mobibot: chatgpt explain quantum computing`        |
| CryptoPrices      | `crypto`                    | `mobibot: crypto btc`                               |
| CurrencyConverter | `currency`                  | `mobibot: currency 17.54 USD to EUR`                |
| Dice              | `dice`                      | `mobibot: dice 2d6`                                 |
| Gemini            | `gemini`                    | `mobibot: gemini what are the colors of a rainbow?` |
| GoogleSearch      | `search`                    | `mobibot: search pixel 11 tips`                     |
| Joke              | `joke`                      | `mobibot: joke`                                     |
| Lookup            | `lookup`                    | `mobibot: lookup www.apple.com`                     |
| Mastodon          | `mastodon`, `toot`          | `mobibot: toot hello mastodon`                      |
| Ping              | `ping`                      | `mobibot: ping`                                     |
| RockPaperScissors | `rock`, `paper`, `scissors` | `mobibot: rock`                                     |
| StockQuote        | `stock`                     | `mobibot: stock GOOG`                               |
| War               | `war`                       | `mobibot: war`                                      |
| Weather           | `weather`                   | `mobibot: weather san francisco`                    |
| WolframAlpha      | `wolfram`                   | `mobibot: wolfram days until christmas`             |
| WorldTime         | `time`                      | `mobibot: time UK`                                  |

## Dynamic Modules and Commands

Built-in modules and commands are discovered through Java's `ServiceLoader`:

- `META-INF/services/net.thauvin.erik.mobibot.modules.AbstractModule`
- `META-INF/services/net.thauvin.erik.mobibot.commands.AbstractCommand`

External plugins are loaded from JAR files in the configured directories:

```properties
# Defaults
modules-dir=./modules
commands-dir=./commands
```

### Plugin JAR Layout

```text
my-plugin.jar
├── META-INF/
│   ├── mobibot-plugin.properties
│   └── services/
│       └── net.thauvin.erik.mobibot.modules.AbstractModule
└── com/example/HelloModule.class
```

The service descriptor lists provider class names, one per line:

```text
com.example.HelloModule
```

Provider classes must have a public no-arg constructor. Plugin JAR dependencies must be shaded into the JAR or placed in the same directory.

### Minimal Module Example

```kotlin
package com.example

import net.thauvin.erik.mobibot.modules.AbstractModule
import org.pircbotx.hooks.types.GenericMessageEvent

class HelloModule : AbstractModule() {
    override val name = "Hello"

    override fun initialize() {
        addCommand("hello")
        addHelp("To say hello:", "%c hello")
    }

    override fun commandResponse(channel: String, cmd: String, args: String, event: GenericMessageEvent) {
        event.respond("Hello!")
    }
}
```

Commands follow the same pattern by extending `AbstractCommand` and implementing `name`, `isOpOnly`, `isPublic`, `isVisible`, `initialize()`, and `commandResponse(...)`.

### Plugin Metadata

Plugins can optionally include `META-INF/mobibot-plugin.properties`:

```properties
name=My Plugin
version=1.0
api-version=1
```

If `api-version` does not match the supported plugin API version (`1`), the JAR is skipped with an error log. If the descriptor is missing, the plugin is loaded with a warning.

The plugin API sources live in [api/src/main/kotlin](api/src/main/kotlin) and are compiled independently to `build/api` during the build.

### Disabling Addons

Modules and commands can be disabled with `disabled-modules` and `disabled-commands` in the properties file. `Seen` and `Tell` are core stateful commands owned by the bot context and are registered automatically.

## Development

### Build and Test

```console
# compile main and test sources (also compiles the plugin API to build/api)
./bld clean compile

# run the test suite
./bld test

# run Detekt
./bld detekt
```

The test suite expects a `local.properties` file with API keys for the network-backed module tests. Without it, those tests fail with missing-key errors.

### Project Layout

| Path                  | Contents                                                                      |
|-----------------------|-------------------------------------------------------------------------------|
| `src/main/kotlin`     | Bot implementation, commands, modules, and loaders                            |
| `api/src/main/kotlin` | Stable plugin API (`AbstractModule`, `AbstractCommand`, contexts, interfaces) |
| `src/test/kotlin`     | JUnit tests                                                                   |
| `src/bld/java`        | bld build configuration                                                       |
| `properties`          | Example `mobibot.properties` and Log4j configuration                          |
| `website`             | Project website                                                               |

## Deployment

A simple background launch:

```console
cd deploy
/usr/bin/nohup java -jar mobibot.jar &
```

The bot writes logs and serialized state under the `logs` directory configured in `mobibot.properties`. Use `-d` / `--debug` when running interactively to see logging on the console.

## Troubleshooting

- **A module is disabled:** check that its required API key properties are set and that it is not listed in `disabled-modules`.
- **A plugin is not loading:** verify the service descriptor path, the provider's public no-arg constructor, and the `api-version` in `META-INF/mobibot-plugin.properties`. Check the logs for `PluginManager` warnings.
- **A command is not responding:** check `disabled-commands` and the bot logs. Exact command names take precedence over prefix matches.
- **Tests fail with missing API keys:** create `local.properties` with the keys used by the network-backed module tests, or disable them.

## Contributing and License

See [CONTRIBUTING.md](CONTRIBUTING.md) for build instructions and [LICENSE.txt](LICENSE.txt) for the project license. Third-party licenses are listed in the [licenses](licenses) directory.
