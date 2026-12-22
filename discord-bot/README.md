# ZYRA Discord bot

`/ask question [log]`, native OWLang (LLVM) on OWCord. The bot shows "thinking", passes the question to ZYRA, and ZYRA
writes the answer into that reply, with the pack attached if it built one. Each user has one conversation per channel.

| Variable | |
| --- | --- |
| `DISCORD_BOT_TOKEN` | From the Discord developer portal |
| `ZYRA_URL` | ZYRA's `https://` address, OWLang's HTTP client accepts nothing else |
| `ZYRA_KEY` | The `discord` key of `ZYRA_API_KEYS` |
| `DISCORD_GUILD_ID` | Optional. Registers the command in one server only, for testing |

```sh
docker build -t zyra-bot discord-bot                                   # compiles and runs the offline tests
docker compose -f compose.ai.yaml --profile discord up -d --build      # next to ZYRA
```

Invite it with the scopes `bot` and `applications.commands`. It needs no intents and cannot read other messages.
Registering `/ask` leaves the application's other commands alone.
