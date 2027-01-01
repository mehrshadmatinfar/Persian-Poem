# Attribution

Persian Poem © 2026–2027 Mehrshad Matinfar. Original app and tooling are licensed under GPL-3.0-only. The Gradle wrapper is distributed under Apache-2.0. The app uses Kotlin, Jetpack Compose and AndroidX, Apache-2.0.

## Literary data

Source: [Ganjoor contributors](https://ganjoor.net/), [ganjoor-data snapshot 2cdd834](https://github.com/ganjoor/ganjoor-data/tree/2cdd8344dcaa40e6a1082525993b958b89025cad). Adapted by selecting books, cleaning markup and whitespace, grouping lines, indexing normalized Persian, and packaging them as compressed SQLite volumes. The catalog, biographies, summaries, and volumes in app/src/main/assets and packs are distributed under [CC BY-NC-SA 4.0](app/src/main/assets/Ganjoor-LICENSE.txt), separate from the application code. No commercial use of the licensed material. The terms do not limit rights in the underlying public-domain works. Each record retains its original Ganjoor URL path. No endorsement implied.

## Traditional Hafez interpretations

[HafezFaalDatabase](https://github.com/mahmoud-eskandari/HafezFaalDatabase/tree/1baf17b46773e9471955e31131a0956e5eeedba2) by Mahmoud Eskandari is distributed under [GPL-3.0](app/src/main/assets/HafezFaal-LICENSE.txt). In January 2027 the project extracted the interpretation field of `Faals.json`, trimmed surrounding whitespace, matched poems by their text, and keyed the results by ghazal path in `hafez-faal.json`. Source rows 353–383 correspond to ghazals 389–419, and rows 384–419 to ghazals 353–388. Placeholder entries for ghazals 452 and 460 were omitted.

## Fonts

- [Vazirmatn](https://github.com/rastikerdar/vazirmatn) by the Vazirmatn Project Authors, [SIL OFL 1.1](app/src/main/assets/Vazirmatn-OFL.txt).
- [Noto Naskh Arabic](https://github.com/google/fonts/tree/main/ofl/notonaskharabic) by the Noto Project Authors, [SIL OFL 1.1](app/src/main/assets/Naskh-OFL.txt).
- [Noto Nastaliq Urdu](https://github.com/google/fonts/tree/main/ofl/notonastaliqurdu) by the Noto Project Authors, [SIL OFL 1.1](app/src/main/assets/Nastaliq-OFL.txt).

## Additional data in 0.2

The offline directory uses the same Ganjoor export, with century labels derived from the recorded lunar Hijri death year or, where absent, birth year. These dates are approximate. The portrait thumbnails are scaled WebP versions of the images supplied in the [Ganjoor Android GDB collections](https://i.ganjoor.net/android/androidgdbs.xml). Credit belongs to Ganjoor and the respective artists. Original images and externally retrieved collections retain their own terms.

## Additional catalog entries in 0.3

The records for Sohrab Sepehri (503), Mehdi Akhavan-Sales (506) and Ahmad Shamlou (502) point to [Ganjoor desktop collections](https://i.ganjoor.net/android/androidgdbs.xml). This repository and APK contain discovery metadata for these records. Their literary texts are obtained directly from Ganjoor on request. No project license is asserted over those texts.
