# compose-fork - vendored upstream sources

The tooling that copies upstream source files **byte for byte** into the repo:
Compose (`JetBrains/compose-multiplatform-core` and the `compose-multiplatform`
umbrella repo), plus Koin, Coil and Pulse. The rules for *what* to vendor and
when to edit a copy instead are in [CLAUDE.md](../../CLAUDE.md), section
"Vendoring philosophy".

## What is tracked

`<module>/src/vendor/` is **gitignored**: a generated artifact. Tracked are:

| File | Purpose |
|---|---|
| `sync.py` | The sync: clones each upstream repo at its pinned ref and copies what every manifest selects. |
| `sync.sh` | Thin wrapper around `sync.py`. |
| `compose.properties` | `NAME=value` pins, one per upstream repo (`COMPOSE_CORE_REF`, `COMPOSE_REF`, `KOIN_REF`, `COIL_REF`, `PULSE_REF`). |
| `check-vendor-clean.py`, `check-vendor-drift.py`, `audit-exclusions.py` | Guardrails; see [TOOLING.md](../../TOOLING.md#vendoring-upstream-code). |
| `format-manifest.py` | **Legacy**, for the old per-file manifest format no manifest uses any more. It skips folder-style manifests. |
| `<module>/compose-fork.txt` | One manifest per vendoring module, next to its `build.gradle.kts`. |

## Manifest format

```
SET_REPO=https://github.com/JetBrains/compose-multiplatform-core@<COMPOSE_CORE_REF>
SET_FOLDER=compose/ui/ui-skiko/src

nonAndroidMain/kotlin/ -> src/vendor/nonAndroid/kotlin/
!nonAndroidMain/kotlin/androidx/compose/ui/graphics/SkiaBackedCanvas.nonAndroid.kt
nativeMain/kotlin/ -> src/vendor/native/kotlin/
```

- `SET_REPO=<https-url>@<ref>` is required before any entry. `<ref>` is a
  literal git ref or a `<NAME>` from `compose.properties`.
- `SET_FOLDER=<path>` sets the upstream base for the entries below it. Declare it
  again to draw from a second upstream module.
- `<src> -> <dest>`: `<src>` is relative to `SET_FOLDER`, `<dest>` to the
  manifest's directory. A source ending in `/` copies every `.kt` under it; a
  file path copies (or renames) one file.
- `!<src>` excludes one file from a folder entry. Use it for a file replaced by a
  local copy (manual vendor `// VENDOR-BASE:` or reimplementation
  `// VENDOR-REIMPL:`) or one the port doesn't want.
- Destinations follow the upstream source set: `src/vendor/common/`, `native/`,
  `nonAndroid/`, `skikoRenderer/`, `skiko/`, ... (match what the module's
  `build.gradle.kts` puts in its source sets).

**Generated tail.** Every sync rewrites, in place, commented `#     | src -> dest`
lines under each folder entry (what it expanded to) and a trailing
`# >>> ---- DIAGNOSTIC GAPS ---- <<<<` block listing upstream `.kt` files under
`SET_FOLDER` that no entry selects, grouped by source set. New upstream files show
up there after a ref bump. Never hand-edit that tail; edit the directives above
it and re-run.

## Running it

```bash
scripts/compose-fork/sync.sh                                    # every manifest
python3 scripts/compose-fork/sync.py :compose:ui:ui             # by gradle path
python3 scripts/compose-fork/sync.py compose/ui/ui              # by module dir
python3 scripts/compose-fork/sync.py koin/koin-compose/compose-fork.txt
python3 scripts/compose-fork/sync.py --gaps navigation3/navigation3-ui  # annotate only, no copy
```

Each upstream repo gets a sparse sibling clone: `../cmp-ref` for
compose-multiplatform-core, `../cmp-ref-<repo-name>` for the others
(`../cmp-ref-compose-multiplatform`, `../cmp-ref-koin`, ...). Override a clone
location with `CMP_REF=<path>` or `CMP_REF_<REPO_NAME>=<path>` (upper-cased,
non-alphanumerics as `_`, e.g. `CMP_REF_COMPOSE_MULTIPLATFORM`).

The sync is idempotent; after it, `src/vendor/` matches the pins exactly. To pick
up a new upstream version, bump the ref in `compose.properties` and re-run - see
"Bump an upstream ref" in [TOOLING.md](../../TOOLING.md#bump-an-upstream-ref).
