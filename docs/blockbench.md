# Blockbench analysis

The analyzer extracts bounded metadata from JSON .bbmodel files with inline outliner groups.
It records geometry names and identifiers, parent group relationships, animation names,
durations, loop modes, texture identifiers and declared resolution.
It never follows external paths, decodes embedded textures or modifies the input.

This is not a full Blockbench schema validator. Newer group-reference formats,
keyframes, transforms, UV geometry, PNG inspection, reference integrity,
format compatibility and integration with the quarantined asset pipeline remain pending.
Treat all extracted strings as untrusted data. Tests use synthetic models.
