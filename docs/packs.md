# Packs

1. The model fills in a `PackSpec`. Ollama or OpenAI enforces its JSON schema, so invented fields and endless lists cannot occur.
2. `PackBuilder` turns it into files: YAML, placeholder textures, armor layers and a Blockbench model with animations.
   It also cleans ids and adds a missing backpack item.
3. `PackLinter` checks the result: ids, fields, materials, mobs, slots, references, paths and sizes.
4. Problems go back to the model, up to three attempts. If the last one fails the user is told that no pack was made.

"Make it stronger" starts again from the stored specification, so the rest of the pack stays the same.

`POST /api/v1/packs/validate` runs the same linter on uploaded packs. It checks the compact format; packs with
`legacy-order` only get the general checks.

ZYRA does not start a Minecraft server. A valid pack has the right format, how it plays must be seen in game. Textures
and models are plain placeholders to replace.

## Checking against CustomiZer itself

`ZYRA_EXPORT_PACK=pack.zip mvn test -Dtest=PackBuilderTest` writes a pack with one of everything. Unzip it into
`plugins/CustomiZer/packs/` and run `/cz pack validate frost_pack`. Do this for every CustomiZer release, because
the linter and `item-materials.txt` describe one version of the format.
