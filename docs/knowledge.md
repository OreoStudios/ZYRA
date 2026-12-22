# Knowledge

`scripts/index.sh <CustomiZer checkout> [public HTML docs]` writes `data/knowledge.jsonl.gz`. Run it for every CustomiZer
release, on a machine that has the source. It also writes `data/code.jsonl.gz`, the private source for the code reader.
Copy that one to the server only if you accept having the source there; without it ZYRA answers from the documentation.

Two kinds of passages go in:

- **Published files**, quoted as they are: guides, public documentation, bundled and showcase packs, default configuration.
  Translated copies (`-fr.html`) are skipped because searches run in English. Answers still follow the user's language.
- **Facts from Java**: configuration keys with defaults, accepted values and messages. No code, comments, class bodies or
  formulas. Payments, marketplace, licence, platform, security and utility packages are left out.

A passage that looks like it contains a credential is skipped with a warning. Read the bundle before you ship it:
`zcat data/knowledge.jsonl.gz | less`.

## Source code

The documentation answers first. Only when it does not hold the answer, a separate model call reads the best matching
methods (found by words and by meaning) and returns facts for a second try. Giving code facts to every question made right answers wrong and slower.
Payments, marketplace, licence, platform, security and utility packages are never included.

## Search

Each question is first turned into its language, a yes or no on "build a pack", and English keywords. The keywords go
through a word search (BM25). If `bge-m3` was installed while indexing, a search by meaning runs too and both rankings are
merged. Without it, or when it fails, the word search continues alone. The model can search again when it needs more.

The index is in memory. A few thousand passages do not need a vector database.
