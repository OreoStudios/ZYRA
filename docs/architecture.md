# Architecture

```
website backend ─┐                       ┌─ knowledge   search in the bundle
Discord bot ─────┼─ security ─ agent ────┼─ diagnostics log problems, addresses masked
test page ───────┘   key, user, limit    ├─ generation  specification → files → check → ZIP
                                         └─ Ollama or OpenAI
```

| Module | Job |
| --- | --- |
| `agent` | Plans a question, answers it or designs a pack, remembers conversations, serves the API |
| `knowledge` | The bundle and hybrid search |
| `ingestion` | Builds the bundle (`index` profile) |
| `generation` | Pack specification, builder, linter and storage |
| `diagnostics` | Finds the lines that matter in a server log |
| `security` | API keys, users, hourly limits |

`ApplicationModules.verify()` checks the module boundaries in the tests.

## Written but not connected

`access`, `assets`, `delivery`, `evaluation`, `infrastructure`, `testing`, `workspaces` and `KnowledgeBoundary` are earlier
prototypes with tests. Nothing calls them. Their pages in this folder describe what they would still need:
licence checks, uploaded Blockbench models, a sandboxed Minecraft server and PostgreSQL, MinIO or Qdrant storage.
