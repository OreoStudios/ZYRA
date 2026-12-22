# Security

- **Knowledge bundle**: what it holds can be quoted to users, so treat everything in it as public. See [knowledge](knowledge.md).
- **Source code** is in `code.jsonl.gz`, which is as private as the repository: anyone who gets the file has the code.
  It is optional. The prompt that holds code never holds the user's message, only an English question written by the
  planner. It returns short facts, and a filter drops those with code, internal names or copied lines. The prompt that
  answers the user only gets the facts. This stops copying, not every description of how something works.
- **OpenAI**, when chosen, receives questions and documentation. It only receives source code with `ZYRA_OPENAI_READS_SOURCE=true`. See [deployment](deployment.md#openai).
- **Keys** are required from every address, also localhost, because a reverse proxy makes all visitors look local.
  ZYRA trusts an application to name its user correctly. Give each application its own key.
- **Users** only reach their own conversations and packs. The same id from two applications is two users.
- **Logs** are reduced to warnings and errors. IP addresses and credentials are masked before the model sees them.
- **Uploads** are read in memory with limits on size and file count, and safe YAML parsing. Nothing is executed.
- **Discord**: mentions are disabled. Attachments are only read from Discord's file host. For the
  support channel the bot sends its token with each message. It is used for that reply only, never stored or logged.
- **The model** can search the bundle and nothing else. It cannot read files, run commands or publish a pack.
- **Menus** in a generated pack can run console commands if the user asked for that. Users should read a pack before
  installing it, as with any download.

Not there yet: a licence check, a check of customers' accounts, an audit log and deletion of old conversations on request.
