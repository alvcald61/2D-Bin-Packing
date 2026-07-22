# 2D-Bin-Packing

Vendored fork of [moisesbaly/2D-Bin-Packing](https://github.com/moisesbaly/2D-Bin-Packing).
Heuristic 2D irregular bin packing. Inside TUPACK it packs **pallet footprints into a truck floor**
(1 bin = 1 truck deck, seen from above).

## Status (as of 2026-07-20)

- Own git repo (not part of the TUPACK repo). Branch `login`, last commit `a4d99d5` 2026-01-19.
- Java 21, Maven, **zero dependencies** — pure `java.awt.geom.Area`.
- **Library only.** `Main.java` and `Example.java` are 100% commented out; there is no runnable
  entry point despite the `mainClass` in `pom.xml`. The CLI usage in `README.md` is stale.
- **No tests.** `src/test` does not exist.
- Consumed by `pallet-sorting-api` as `org.packing:2d-bin-packing:1.0.0` from the local `~/.m2`.

### Local changes vs upstream
- `MArea`: added `type` field + getter/setter and a `(MPointDouble[], int, String type)` ctor — set nowhere, read nowhere.
- `Utils`: reformatted (2-space), `colors` moved to `List.of`, added `preprocessing(MArea, Rectangle2D.Double)`
  (non-static, throws raw `Exception`, currently unused).
- `pom.xml`: source/target 21, javadoc plugin commented out.

## Build & consume

```bash
mvn clean install        # publishes to ~/.m2, which is what pallet-sorting-api resolves
```

Any change here is invisible to the API until `mvn install` is re-run and the API is rebuilt.

The jar is ~9.4 MB because `src/main/resources` holds 24 MB of `Shapes*.txt` sample sets that get
packaged. Three stale copies of that jar exist: `~/.m2`, `pallet-sorting-api/lib/`, and
`pallet-sorting-api/src/main/resources/` — only the `~/.m2` one is actually used.

## API surface

```java
Bin[] bins = BinPacking.BinPackingStrategy(MArea[] pieces, Dimension bin, Dimension viewPort);
Bin[] bins = BinPacking.BinPackingStrategy(pieces, bin, viewPort, packageSeparation, borderSeparation);
bins[i].getPlacedPieces();   // MArea[]: getID(), getRotation(), getBoundingBox2D() -> lower-left X,Y
```

Everything is in **integer-ish units in a Java (Y-up) cartesian plane**. Callers scale: the API
multiplies metres by `FACTOR = 1000` to get millimetres.

## Algorithm

`BinPackingStrategy` loops opening a new `Bin` until every piece is placed. Per bin, three phases:

1. **`BBCompleteStrategy`** — Maximal Rectangles over bounding boxes. Pieces sorted descending by
   area; for each, `findWhereToPlace` picks the free rectangle with the tightest fit (best-short-side),
   trying 0° and 90°. After placing: `splitScheme` → `computeFreeRectangles` → `eliminateNonMaximal`.
   Then `moveAndReplace` sweeps small pieces into the concave holes of bigger ones (only helps
   irregular pieces; a no-op for rectangular pallets). Repeats while anything moved.
2. **`compress()`** — gravity toward the lower-left corner, 1 unit at a time, until nothing moves.
3. **`dropPieces`** — leftovers are dropped from the top at horizontal steps of
   `width / DIVE_HORIZONTAL_DISPLACEMENT_FACTOR`, trying each angle in `ROTATION_ANGLES`.

Collision is exact geometry (`Area.intersect`), not bounding boxes — that is where the time goes.

### Separations

`packageSeparation` (free space between any two pieces, on all sides) and `borderSeparation` (free
space between the bin border and any piece) are per-call arguments of `BinPackingStrategy`, in bin
units. They **do not stack**: a piece against the border keeps `borderSeparation`, not
`borderSeparation + packageSeparation`.

Neither is implemented as a placement rule — the placement code is untouched. Instead:

1. Every piece is grown by `packageSeparation / 2` on all sides (`Utils.inflate`, via a
   `BasicStroke` of double the width centred on the contour). Two grown pieces placed flush leave a
   full `packageSeparation` between the real ones.
2. The bin is shrunk by `borderSeparation - packageSeparation / 2` on each side — only what the
   growing did not already provide. That is what stops the two separations from adding up.
3. `Bin.shrinkToRealPieces` swaps the grown pieces back for the real ones, shifted into the real
   bin, so callers see real sizes and the real bin dimensions.

Consequences worth knowing:

- `borderSeparation < packageSeparation / 2` is raised to `packageSeparation / 2` (the shrink is
  clamped at 0). Asking for a border smaller than half the gap between pieces is not expressible.
- The border applies to **all four sides**; a piece spanning the full usable area lands at exactly
  `borderSeparation` from each one. Note the packing pushes pieces towards one corner, so in a bin
  that is not full the two opposite borders are simply slack — that is not a separation being lost.
- `Utils.inflate` grows rectangles arithmetically instead of by boolean union. The union leaves a
  float error of a few ulps and the **integer** bounding box the packing uses (`Area.getBounds`)
  rounds it outward, wasting up to 2 units per piece and rejecting exact fits. Irregular pieces
  still go through the union and keep that ~1 unit of slop, always in the safe direction.
- With both separations at 0 the result is byte-identical to the old 3-argument behaviour.
- Separations reduce the usable area, so a load that used to fit in one bin may now need two. The
  greedy `findWhereToPlace` also picks rotations by tightest-fit, which with grown pieces can lay
  out a row where a grid would have fitted. Both are heuristic limits, not separation bugs.

`main/SeparationCheck.java` packs 4 pieces and asserts every gap. No test framework — run it:

```bash
mvn exec:java -Dexec.mainClass="org.packing.main.SeparationCheck"   # writes SeparationCheck.png
```

### Tuning: `core/Constants.java`

| Constant | Current | Effect |
|---|---|---|
| `DIVE_HORIZONTAL_DISPLACEMENT_FACTOR` | 3 | Finer horizontal steps when dropping |
| `DX_SWEEP_FACTOR` | 10 | Finer horizontal sweep inside a container piece |
| `DY_SWEEP_FACTOR` | 2 | Finer vertical sweep |
| `ROTATION_ANGLES` | `{0, 90}` | Angles tried per piece |

Higher = better packing, exponentially slower. `{0, 90}` is right for rectangular pallets; extra
angles only pay off for oblique shapes.

## TUPACK integration

`pallet-sorting-api/.../order/application/packing/TwoDimensionPackingSolution.java` (`@Service("2D")`):

- Each pallet becomes `new MArea(new Rectangle(0, 0, w*1000, l*1000), id)`, repeated `quantity` times.
- Truck deck = `Dimension((width - 0.1) * 1000, length * 1000)` — `RIGHT_PADDING = 0.1 m` clearance.
- Candidate trucks are filtered by weight/area/height/volume/availability, then tried in order;
  **a truck is accepted only if `bins.length == 1`** (everything fits in one deck).
- Outputs go through `utils/SolutionUtils.java` → a `.png` render and a `Bin-N.txt` placement file.

Not yet wired: `RIGHT_PADDING = 0.1` there is a hand-rolled, one-sided version of
`borderSeparation`. To use the real thing, pass the truck's full dimensions plus
`borderSeparation` to `BinPackingStrategy`, and the same value as the 5th argument of
`Utils.drawMAreasToFile` in `SolutionUtils.drawbinToFile` so the margin shows in the image.

## Input file format (only used by the unused `Utils.loadPieces`)

```
2000 1170                  bin width height
2                          number of pieces
0,0 4,0 4,4 0,4            piece contour, counter-clockwise
@ 1,1 2,1 2,2 1,2          '@' prefix = hole punched in the previous piece
```

## Gotchas

- Java coordinate system, Y up; images are flipped on write (`Utils.flipAroundX`).
- `MArea` extends `java.awt.geom.Area`; `new MArea(area, id)` is the copy ctor — mutating methods
  (`move`, `rotate`, `placeInPosition`) change the instance in place.
- `Bin.sweep` has `while (true)` loops with no iteration cap. Bad geometry can hang the request thread.
- A piece bigger than the bin used to loop forever allocating empty bins; `BinPackingStrategy` now
  throws `IllegalArgumentException` as soon as a bin ends up empty. Callers that try several bin
  sizes in a row (the API's truck loop) should catch it and move on to the next candidate.
- Rotation is accumulated in `MArea.rotation` and reported in the output file; downstream must
  apply it around the piece's own origin.
