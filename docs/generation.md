# Pack generation foundation

PackGenerator assembles exact, trusted template bytes into a deterministic ZIP.
The caller selects template IDs and an exact target version. Unknown IDs, unsafe paths,
case-insensitive duplicate paths, more than 128 files or over 2 MiB of YAML are rejected.
These limits are initial prototype defaults.

The catalog must be supplied by a trusted server-side approval process, never by customers
or model output. No real CustomiZer templates have been imported; test YAML is synthetic
and does not assert any supported CustomiZer keys.

Remaining: actual versioned schema and template catalog, typed parameter substitution,
AI planning, asset and animation reference resolution, workspace authorization,
pack manifest and binary asset assembly, validation, repair and Minecraft testing.
The ZIP is an assembly prototype, not a verified installable CustomiZer pack.
