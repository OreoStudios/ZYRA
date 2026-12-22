# API

Every request needs `X-Zyra-Key`, the key of the calling application, and `X-Zyra-User`, the id of the user that
application has authenticated. Never put the key in a web page: the website's own backend calls ZYRA.

| Request | Purpose |
| --- | --- |
| `POST /api/v1/agent/ask` | `{"message": "...", "conversationId": null}`. Questions, pasted logs and pack requests |
| `GET /api/v1/packs/{id}` | Downloads a pack built for this user |
| `POST /api/v1/packs/validate` | Multipart field `file`, a pack ZIP. Returns `valid` and `problems` |
| `POST /api/v1/discord/ask` | Used by the Discord bot, answers 202 and edits the Discord reply later |
| `POST /api/v1/discord/message` | A message of the support channel. Answers 202, then replies in Discord if the message needs support |
| `GET /api/v1/status` | Public |

An answer looks like this. Send `conversationId` back to continue, `pack` is null when none was built.

```json
{"message": "...", "conversationId": "uuid", "sources": ["Guide > Seats"], "pack": {"id": "uuid", "name": "frost_pack"}}
```

401 unknown key, 400 missing user or message, 429 hourly limit, 503 busy (see `Retry-After`), 502 the model failed.

Conversations live in memory: 12 turns each, 1000 conversations, gone after a restart. Packs are kept on disk.

## Settings

| Variable | Default | |
| --- | --- | --- |
| `ZYRA_API_KEYS` | required | `website=<key>,discord=<key>`, at least 24 characters each |
| `ZYRA_PROVIDER` | `ollama` | `ollama` or `openai` |
| `ZYRA_OPENAI_READS_SOURCE` | false | Send matching source code to OpenAI when the documentation lacks the answer |
| `ZYRA_CHAT_MODEL` | `qwen3:8b` | Any Ollama model that supports tools |
| `OPENAI_API_KEY` | | Required for `openai` |
| `ZYRA_OPENAI_MODEL` | `gpt-6.1-terra` | `gpt-6-luna` is cheaper, `gpt-6.2-sol` stronger |
| `ZYRA_OPENAI_EFFORT` | `low` | `none`, `low`, `medium`, `high`: reasoning before each answer |
| `ZYRA_REQUESTS_PER_HOUR` | 40 | Per user |
| `ZYRA_PARALLEL` | 1 | Questions at the same time, raise it with `OLLAMA_NUM_PARALLEL` |
| `ZYRA_CONTEXT` | 12288 | Ollama only: model context in tokens |
| `ZYRA_MODEL_TIMEOUT` | 5m | Per model call |
| `ZYRA_THINKING` | false | Ollama only: slower, for reasoning models |
| `ZYRA_KNOWLEDGE_BUNDLE`, `ZYRA_CODE_BUNDLE`, `ZYRA_PACKS` | `data/...` | File and folder |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | |
