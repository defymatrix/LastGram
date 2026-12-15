# Device acceptance and targeted polish

## 13.2.6 — user report, 2026-12-15

User reported passing in-place upgrade, accounts and preferences, branding, updates, normal messaging and background notifications, media, calls, multi-account switching, Saved Messages, Premium/Stars screens, username and numeric-ID lookup, registration-date display, browser/ad blocking, translation, customizations, proxy switching, widgets and subjective responsiveness. No crashes/freezes/heating reported. Plugin-engine testing is not applicable to the Lite build. Force-stop suppresses notifications (Android stopped-package behavior); verify normal delivery resumes after launching again. User reported an extension issue with settings backup and requested removal of the standalone Open-source notices row. Network capture, fresh install/login, measured runtime comparisons and detailed billing transactions remain unverified.

## 13.2.7 — proposed polish

New settings exports use .lastgram, retaining case-insensitive recognition of legacy .extera files and both manifest path patterns. Backup content, decoding, import validation, share flow and schema remain unchanged. Keep upstream attribution and link required by ADDITIONAL_TERMS.md section 1 in the legal notice dialog accessible from the existing Source Code row, rather than maintaining a separate row. Source Code now offers both LastGram and upstream source links. No external requests are triggered by merely showing the dialog. No changes to Firebase, billing, plugin stubs, notification lifecycle or Telegram core.

Before merge: compile the Lite ARM variants, verify package/version/signing, test fresh export, legacy import, file opening through Android and from Telegram, and both source links. Expected ARMv7/ARM64 codes: 73081/73085. Network traffic verification remains pending.
