# KYS Server Mod

A server-side NeoForge mod for Minecraft 1.21.1. Players do not need to install it.

## Commands

| Command | What it does |
| --- | --- |
| `/kms` | Kills you, the same way `/kill` does. It only works on yourself. |
| `/kys <player>` | Sends `<player>` a request: `<you> request you to kys [✔accept] [❌reject]` |

When the player clicks the buttons:

- **✔accept** kills them. The death message is `<you> tell <player> to kys and they do`.
- **❌reject** sends you a message that they rejected the request.

A request expires after 60 seconds. The buttons run `/kysaccept <name>` and `/kysreject <name>`.

The server console, RCON and command blocks can also run `/kys <player>`. The request then comes from `Server`, and the death message is `Server tell <player> to kys and they do`.

<img width="1340" height="716" alt="image" src="https://github.com/user-attachments/assets/391eba85-34bd-4784-9242-89b3998d891f" />

## Install

Download `kys_server_mod-<version>.jar` from [Releases](../../releases) and put it in the `mods` folder of your NeoForge 1.21.1 server.

## Build

```sh
./gradlew build
```

You need JDK 21. The jar is written to `build/libs/`.
