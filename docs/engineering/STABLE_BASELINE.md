# LastGram stable baseline

Decision 2026-12-15: LastGram is a conservative personal Telegram client fork, not a new security or performance architecture. Respect upstream maintainers and preserve existing features wherever possible. The goal is independent identity and services, personalisation and maintainability. Main remains untouched until explicit release approval.

## Release lineage

- Upstream: exteraSquad/exteraGram 13.2.2, verified shared commit b4d852f48f2734a0bee1a74a0939be621612262a.
- Last APK build known to pass: LastGram 13.2.9, df4373bb8b34d42f82a8ba17550b172aec67b33f, run 49506457852. Signed ARMv7 and ARM64 assets published. Actual 13.2.9 snapshot restoration still needs explicit device confirmation. Do not call the build device-verified simply because it compiled.
- Stabilization candidate: 13.2.10 on work/lastgram-security-maintenance, PR #7. Keep 13.2.9 release immutable.
- No new feature work until one candidate has passed build and device acceptance and the maintainer has approved it.

## Decisions after reviewing accumulated work

| Area | Decision |
| --- | --- |
| Identity | Keep LastGram package, existing signing lineage, launcher artwork, branding, upstream attribution and unchanged internal compatibility identifiers. |
| Inherited API, bots, remote config | Keep disconnected. These are the actual independence requirements; never reconnect a third-party upstream backend to restore a feature. |
| Firebase | Keep own configuration, FCM and login integrations; no direct Analytics, Crashlytics or unused Remote Config. Resolve dependencies on the next normal build. Do not remove other dependencies based solely on names. |
| Android | Restore prior SMS receiver, permissions and four exported service declarations to the 13.2.9 state. Do not change upstream authentication, media, location, backup or component contracts speculatively. |
| Runtime | Restore upstream proxy polling, HTML widget engine prewarming and preference-gated adblock preloading. No measured benefit justified the earlier performance deviations. Adblock obtains public filter/scriptlet data from uBlock/AdGuard/CDN sources, not exteraGram backend. |
| AI and custom widgets | Restore existing redirect behavior and remove the new interceptor/policy. Keep user-selected providers, HTTP/local server compatibility, system DNS, safe request identity/logging and exact provider-host routing. The latter fixes a concrete case of misrouting a custom endpoint; test custom and built-in providers. |
| Settings import | Keep the narrow guard against silently reusing a saved widget API credential for a changed request after import. Identical ID/request retains existing secrets. Changed/removed request clears its old credential; re-enter if needed. Test ordinary import and altered widget definitions. No encrypted-store migration or changes to backup format. |
| Personalisation | Keep local folder roles, signed cosmetic supporter badges, optional manual settings transfer and legacy local backup compatibility. No new backend. |
| Copy | Keep concise English LastGram-specific strings and the necessary privacy disclosures. Preserve upstream wording, layout and translations. |
| Release | Keep signature, package, version and ABI verification, runtime dependency report, immutable release assets. No additional application dependency or feature. |

## Known differences from upstream (not a hidden feature removal)

The exteraGram service-dependent functionality cannot be restored by simply enabling its old services. External numeric-ID lookup now only resolves locally known peers; registration dates remain local estimates/Telegram data; automatic upstream updates are replaced by manual LastGram Releases; external live now-playing profile sharing, upstream supporter entitlements/donation/transfer and remote catalog/config searches are unavailable. Local saved music, ordinary username lookup, Telegram Premium/Stars, settings export, chat folders, media and other Telegram features remain. Local folder-role settings and manual Saved Messages snapshots are the current independent substitutes for upstream cloud settings; no automatic cross-device synchronization is claimed. Keep these limits explicit. If a missing feature matters to the maintainer, design an independent replacement separately, not as an unreviewed release change.

## Acceptance

1. Scoped source and JVM tests; inspect final diff for regressions and unwanted service references. Compare restored component and runtime files to prior upstream-compatible versions.
2. One normal signed Lite ARMv7/ARM64 candidate build. Read the actual resolved Firebase and measurement components, inspect APK identity/signature/ABI, and verify published assets. No heavy duplicate builds. 
3. Install in place, no uninstall or data wipe. Test existing accounts, messaging, calls, media, notifications, proxies, browser/adblock, widgets, translations and AI, ordinary and legacy backups, snapshot opening/restoration, owner/admin folder filters and badge refresh. Test login on a secondary account where safe. Check changed widget definition credential behavior; do not expose real secrets in tests.
4. If a regression is found, fix that flow or restore the known-good implementation before approval. Keep previous APKs available. Do not merge main or declare stable before the maintainer's device acceptance.
5. After approval, use upstream-first updates on an integration branch. Preserve local changes as small reviewed patches. Treat Full-only features separately; the delivered client is Lite.

Limits: source review and focused tests do not establish zero upstream network traffic, device compatibility, actual Firebase account ownership or a complete resolved/packaged dependency audit. The broad security experiment is documented historically in SECURITY_REVIEW.md; its generic restrictions are not the current baseline. Existing upstream behaviors are intentionally restored even where hypothetical hardening could reduce attack surface; no claim of a comprehensive security audit.
