# ZYRA Discord adapter

Initial OWLang gateway adapter follows the actual OWCord command_router example.
https://github.com/OW-Programing-Language/OWCord/blob/main/examples/command_router/main.ow

For local development, follow OWCord's build instructions, then copy main.ow into
examples/zyra/main.ow inside the OWCord checkout and run it using the documented JVM provider.
Configure DISCORD_BOT_TOKEN, DISCORD_APPLICATION_ID and DISCORD_GUILD_ID through environment variables.
Use a dedicated development guild. Guild command synchronization may replace existing commands;
use a dedicated ZYRA application rather than a shared bot.

The /zyra command reports adapter availability privately. It does not claim backend availability.
No token or customer data belongs in Git.

Remaining: pin SDK and compiler revisions, reproducible build, typed /ask command,
authenticated backend HTTP transport, deferred response worker, message handling,
attachment processing, offline and human-initiated live interaction tests.
The verified upstream example uses a JVM transport provider; native LLVM compatibility
must be established separately. No JDA, Node.js or Python bot framework is used.
