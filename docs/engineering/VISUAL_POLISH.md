# LastGram 13.2.11 visual polish

Based on signed 13.2.10 stability preview (ab56c3a). Requested scope only: default pink ribbon/plane artwork, additional Black variant, remove the settings-footer attribution line and Source Code dialog, simplify cloud restore copy.

- User selected the generated pink and black artwork following supplied visual references. The actual images were cropped to the visible tile, with edge extension for the adaptive viewport and high-quality WebP encoding. The four assets total 72,358 bytes. No generated backgrounds or extra graphics beyond the approved art.
- Keep all existing launcher IDs, alias names and icon options; add Black as a disabled-by-default alias. Default release launcher, round fallback, settings header and Android 12+ splash use pink. Beta and themed monochrome resources remain unchanged. Legacy icons have their own rounded bitmap.
- Source Code opens LastGram's repository directly. Credit is removed from the two marked locations, not from the app: Other > Licenses retains the attribution and clickable upstream repository as required by ADDITIONAL_TERMS.md. Existing source notices remain.
- Restore Settings confirmation reads "Apply saved settings and folder roles?" with Restore/Cancel. The original same-account, source, schema, file routing, and folder validation remain in place. Save-side privacy information remains.
- No changes to Telegram core, account/login, Firebase, service independence, dependencies or prior functionality. Check the final diff, asset decoding, launcher catalog/aliases and strings; build one signed Lite candidate and verify on device.
