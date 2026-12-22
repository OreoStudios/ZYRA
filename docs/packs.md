# Packs

1. The model fills in a `PackSpec`. Ollama or OpenAI enforces its JSON schema, so invented fields and endless lists cannot occur.
2. `PackBuilder` turns it into files: YAML, placeholder textures, armor layers and a Blockbench model with animations.
   It also cleans ids and adds a missing backpack item.
3. `PackLinter` checks the result: ids, fields, materials, mobs, slots, references, paths and sizes.
4. Problems go back to the model, up to three attempts. If the last one fails the user is told that no pack was made.

Before the first attempt `Interviewer` decides whether enough is known. If not, ZYRA asks, at most three times in a row, and the
user can always answer "you decide". Simple requests are built at once.

## Uploaded models

A `.bbmodel` sent on Discord (10 MB at most) becomes a creature with its own file inside the pack:

- Clips named like idle, walk, run, attack, hurt or death are connected to those events, also as `animation.dragon.walk` or `DragonWalk`.
- A skill can name the clip that shows it. Its effect lands halfway through the clip.
- The model file gets the pack id in front, and the creature id must differ from the model name: both are shared by all packs.
- The hitbox follows the height of the model and its scale. The base mob is always a husk.
- Models saved with Blockbench 5 get a `.properties` file with `animation-axes=blockbench`.

Furniture, hats, armor and weapons cannot be made from a `.bbmodel` here. The language model only sees the file name, size and
animation names. The file is kept for a week, at most ten per user, so the conversation can go on.

## Changes

"Make it stronger" starts again from the stored specification, so the rest of the pack stays the same.

`POST /api/v1/packs/validate` runs the same linter on uploaded packs. It checks the compact format; packs with
`legacy-order` only get the general checks.

ZYRA does not start a Minecraft server. A valid pack has the right format, how it plays must be seen in game. Textures
and models ZYRA adds itself are plain placeholders to replace.

## Checking against CustomiZer itself

`ZYRA_EXPORT_PACK=pack.zip mvn test -Dtest=PackBuilderTest` writes a pack with one of everything. Unzip it into
`plugins/CustomiZer/packs/` and run `/cz pack validate frost_pack`. Do this for every CustomiZer release, because
the linter and `item-materials.txt` describe one version of the format.
