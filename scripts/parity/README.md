# Parity harness

Renders every `:demo` screen on the **native** stack (this port, Kotlin/Native)
and on the **JVM** stack (stock Compose Desktop) from the *same* commonMain
composables, then pixel-diffs them per screen. It's a regression net: a screen
whose difference jumps above its baseline is a port bug (missing content, wrong
shape or colour, broken clip).

```bash
python3 scripts/parity/parity.py                     # all screens (builds first)
python3 scripts/parity/parity.py Buttons Shapes      # a subset
python3 scripts/parity/parity.py --no-build          # reuse the last renders
python3 scripts/parity/parity.py --gpu=opengl        # force a native driver (auto|cpu|metal|opengl)
python3 scripts/parity/parity.py --target=linuxX64   # explicit native target
python3 scripts/parity/parity.py --update-baselines  # re-seed baselines.json from this run
```

Output goes to `build/parity/` (gitignored):

- `<pct>_<Name>_compare.png` - native | jvm | amplified diff, side by side
- `<pct>_<Name>_diff.png` - the amplified difference heatmap alone
- `report.txt` - screens ranked by % differing

The zero-padded `<pct>` prefix makes a plain file listing sort worst-first.

## The gate

`baselines.json` holds each screen's expected % per native target (key:
`macosArm64`, ...). A screen fails when it exceeds its baseline by more than
max(3 points, 25%), and the script exits non-zero. A target with no baselines
runs without gating (it says so). Re-seed with `--update-baselines` only when a
difference legitimately moved, and say why in the commit.

Since 1.13 both stacks use upstream's text engine and the same bundled Noto
fonts, so most screens differ by well under 1% (2026-12-02, macOS: all under 6%,
the date pickers highest).

## Reading the result

- **faint doubled text, dark shapes**: sub-pixel text drift, normal.
- **a solid bright block, or a shape on one side only**: a real regression.
  Open the `_compare.png` to see which stack is wrong.

## Requirements

- Runs the native leg for the host's target: macosArm64, linuxX64, linuxArm64 or
  mingwX64 (no Intel macOS). The JVM leg is host-neutral.
- Pillow (`pip install pillow`).
- The JVM leg renders every screen in one process
  (`:demo:run --args=--screenshot-all=<dir>`); the native leg launches the exe
  once per screen.
