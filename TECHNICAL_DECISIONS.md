# Decisions
- Single module at first; split into Gradle modules when features justify it.
- Versions are a conservative set chosen from memory, not the latest; CI must confirm them.
- Room is added when there is data to store.

- Search uses PdfBox-Android 2.0.27.0 (Apache 2.0), one page at a time. Releases are infrequent.

- Annotations: one atomic JSON file per document, coordinates as page fractions. Room is not needed yet.

## PDF libraries (provisional; re-check maintenance and license before adding)
- Rendering: Android PdfRenderer. No dependency; limited text features on older Android versions.
- Page tools and text extraction: PdfBox-Android (Apache 2.0); check maintenance and memory use.
- Avoid unless AGPL or a paid license is acceptable: MuPDF, iText.
- Scanner: ML Kit Document Scanner; on-device, but needs Google Play services.
