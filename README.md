# MORESDR – Professional Surveying Tools
**Developed by SURVEYOR SHABANA**

An offline-first Android surveying engineering suite built in Kotlin with Room SQLite persistence, Sokkia SDR33/SDR20/SDR24 file engine, interactive CAD/DXF viewer, geodetic coordinate converter (WGS84, UTM, MGRS, Egyptian ATM Red/Purple/Blue Belts), GNSS field logger, and survey adjustment tools.

## Completed Modules
1. **Project Manager** — Multi-project isolation, 14 metadata fields, duplicate, archive, delete confirmation, pull points, full JSON backup/restore via Storage Access Framework.
2. **SDR Tools** — Multi-file Sokkia SDR33/SDR20/SDR24 parser with version detection and corrupt-line recovery, tabular viewer/editor, verified round-trip SDR exporter, batch merge/split/compare/renumber/code-replace.
3. **Point Manager** — Search, sort, multi-select distance & area, duplicate detection, bulk code & renumber, import/export CSV, TXT, pure-Kotlin XLSX, DXF, PDF.
4. **CAD / DXF Viewer** — Pan/zoom/fit Canvas renderer (`POINT`, `LINE`, `POLYLINE`, `LWPOLYLINE`, `CIRCLE`, `ARC`, `TEXT`, `MTEXT`, `BLOCK`/`INSERT`, `LAYER`), Layers Manager, Entity Inspector, 2-Pt & Multi-Pt Distance, Closed Area & Perimeter, DXF & PDF export, and binary DWG header version inspector.
5. **Coordinate Converter / ATM & UTM / MGRS** — Geographic DD/DMS, UTM (Zones 1–60 N/S), MGRS forward/inverse, Egyptian ATM (Red, Purple, Blue Belts + Custom/MTM) with documented Helmert 1906 / Old Egyptian 1907 datum parameters, batch conversion.
6. **GPS / GNSS** — Live `FusedLocationProviderClient` + `GnssStatus` satellite breakdown, DD/DMS, explicit separation of WGS84 ellipsoidal height vs user-supplied geoid undulation MSL, UTM/ATM readout, single & continuous project logging.
7. **OBS / SET-OUT / BM** (Pro / 3-Day Trial) — Dual-face FL/FR reduction, visual stakeout radar & guidance, multi-observation Benchmark quality analysis & outlier detection.
8. **Survey Calculations, Traverse & Leveling** — Inverse, Polar, Closed Traverse (Bowditch & Transit Rule + Misclosure), Differential Leveling, Area, Intersection, 2/3-Pt Resection, Offset, Horizontal Curve, Cut & Fill, Slope, Prismoidal Volume.
9. **991-Class Scientific Calculator** — DEG/RAD/GRAD, Trig/Inverse Trig, Log/Power/Roots, Memory, DMS conversion, Polar/Rectangular helper.
10. **Settings, Localization & Audio** — English (LTR) & Arabic (RTL), Light & Dark Field Themes, Point-saved tone, Egyptian Arabic first-launch TTS welcome.
11. **Subscription & Developer Area** — Google Play Billing (`moresdr_pro_monthly`, 10 EGP/mo, 3-day trial) + SHA-256 gated Developer SketchUp 3D wireframe/extrude module.

## External Commercial SDK Notices
- **Binary `.dwg` Geometry Decoding & Conversion**: Proprietary format requiring commercial ODA Drawings SDK or Aspose.CAD (or GPLv3 LibreDWG NDK). The built-in DWG Inspector accurately detects DWG version signatures (`AC1012`–`AC1032`) and guides conversion to ASCII DXF.
- **Binary `.skp` File Format**: Requires licensed Trimble SketchUp C API SDK. The Developer 3D module supports native 3D wireframe/extrude modeling and DXF export.
- **Google Play Billing**: Requires publishing the signed app bundle to Google Play Console with subscription ID `moresdr_pro_monthly`.

## Building Locally & CI
```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```
GitHub Actions workflow `.github/workflows/android-build.yml` runs all unit/Robolectric tests and publishes the debug APK under artifact **`MORESDR-ANDROID-APK`**.
