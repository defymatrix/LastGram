# LastGram 13.2.12 branding consistency

Based on 13.2.11 (06b4180). Resource-only patch, no runtime logic, dependency, manifest, launcher alias or application identity changes. Audit run 49592808045 inspected 4,589 Java/Kotlin/XML files in the selected Lite/main source and resource trees.

- Notification PNGs: five existing densities, same dimensions and resource name; white/alpha silhouette traced from the approved pink plane, simplified for legibility. Preserve BitmapFactory decoding, system tinting, and existing custom icon pack resolution. Ribbons/cloud details intentionally omitted at small sizes.
- Android themed launcher monochrome, built-in LastGram monochrome/vector variations and pre-26 fallbacks use the same fold silhouette. Existing variant colors, options and contributor artwork remain unchanged. Existing built-in alternate icon packs can still supply their own UI glyphs; do not override user customization.
- Existing contact/authenticator/call person resource ic_launcher_dr: five density-specific bitmap replacements using the approved pink artwork. Chat/caller avatars remain unchanged.
- Dark-mode splash references now use the pink launcher like the light-mode splash. Existing dark backgrounds, duration and theme behavior preserved.
- Default preferences glyph and export watermark updated to LastGram. Watermark remains a tintable vector, with glyph outlines of the LastGram name. No watermark preference or export behavior changed.
- Onboarding uses the updated shared plane mark without altering its existing native animation. Telegram Terms of Service logo, functional send controls, icon-pack artwork, and legal attribution intentionally retained. No attempt to replace official Telegram branding where it denotes Telegram rather than LastGram.

Original pink/black launcher assets are unchanged. Actual rendering in system notification shade, themed launcher, contact UI, export and dark-mode splash needs device confirmation. Do not claim every arbitrary dynamic icon pack or native embedded asset has been replaced.
