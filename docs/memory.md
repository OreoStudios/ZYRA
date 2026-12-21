# Personality and conversation memory

ZYRA's system prompt is centralized and used by the local AI service.
The bounded in-memory conversation component separates sessions by customer and conversation UUID,
retains at most 12 turns per session and evicts least recently accessed sessions above 1000.
It supports explicit reset and immutable history snapshots.

Memory is not connected to the public question endpoint: customer identity must be derived
from authenticated server-side credentials, never trusted from arbitrary request fields.
Remaining work: authenticated session resolution, role-preserving prompt assembly,
concurrent turn ordering, persistent storage, expiry, deletion and integration tests.
The current question endpoint remains stateless.
