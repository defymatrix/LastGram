# Maintaining LastGram across upstream updates

LastGram is based on exteraGram, itself based on Telegram Android. Preserve attribution and compatibility; do not treat it as a new app architecture. Verified 2026-12-15 through the GitHub repository and Git commit APIs: LastGram is a direct fork of exteraSquad/exteraGram. Both main branches resolved to b4d852f48f2734a0bee1a74a0939be621612262a (commit message: chore: release exteraGram 13.2.2 source; parent 6f78031aafd7f27e0dfaa31a207715569a6df1a2). This is the verified upstream baseline, not the latest LastGram candidate. Normal ancestry-aware integration is possible; recheck merge-base and submodule pins at each actual update.

## Patch boundaries

| Area | Preferred ownership / conflict surface |
| --- | --- |
| Identity, resources, settings | LastGram resources and existing preference modules; keep package namespaces, preference keys and old file formats stable |
| Numeric ID resolution | Local peer lookup module; keep Telegram storage/controller integration minimal |
| Folder roles and snapshots | FolderRoles, backup and SnapshotFileIdentity; keep the native document dispatch hooks short |
| Supporter registry | LastGramSupporters, SupporterManifest and signing tool; preserve minimal badge/profile hooks and existing native Telegram indicators |
| AI provider routing | ProviderHost and existing REST backend; no new service or SDK |
| Telegram core | Review ChatActivity, ProfileActivity, MessagesController, ApplicationLoader, AndroidUtilities, FileLoader/SendMessagesHelper contracts and the manifest at each upgrade; prefer small adapters over broad rewrites |
| Release tooling | Existing Lite split APK workflow; retain app ID, signer, version codes, native ABI pins and prior release |

## Update procedure

1. Record known-good release commit, exact upstream source commit/tag and recursive submodule SHAs; preserve an immutable rollback baseline. Obtain the upstream source with full history where available; verify merge-base. If history was imported without ancestry, use a verified source snapshot comparison, not an unrelated-history merge into main.
2. Create a disposable integration branch from the known-good LastGram commit. Inspect upstream changes and replay/merge narrow patches in dependency order. Keep upstream code and LastGram-specific commits separate; do not squash unrelated changes or rename packages to resolve conflicts.
3. Review conflict surfaces above and check source inventories, tests, backup formats, resource names, license notices and disabled upstream service boundaries. Compare new manifest permissions/exported components, Gradle dependency graph and submodule changes to the previous candidate.
4. Build and verify both Lite split APKs once the source is coherent. Verify APK package ID, version codes, signature continuity and native ABI contents. Test update without clearing data, login, notifications, calls, media, settings, local lookup, roles, snapshots and badges. No production merge before explicit approval.
5. Record verified upstream SHA/tag, integration commit, tests, remaining gaps and release assets. Keep registry updates on their separate branch.

Avoid speculative cleanup. A conflict-prone hook may merit isolation when it is touched, but a bulk refactor of working Telegram code creates more maintenance risk than it solves.

## Release continuity

Both signed 13.2.8 and 13.2.9 APK pairs reported certificate SHA-256 a885c57af283304c938dfcd0ce0b78d6cad00fc3bfe1264c12c1af56ec6ca362 in their successful build logs. Pin this public certificate digest, check exact versionName/versionCode and APK native ABI inventory, and refuse overwriting an existing published release. Deliberate signer rotation requires an explicit Android-compatible migration plan. The normal split build also reports resolved Firebase and measurement modules for each Lite ABI without automatically excluding dependencies. These new workflow checks need execution on the next candidate.

## UI text rules

Use native Telegram wording and existing resource IDs where the meaning matches. Short action labels, sentence-case explanations, no sales language, no repeated title, no unnecessary technical details. Preserve safety disclosures and format arguments. New text in English is the fallback; translated resources need review when changed. Avoid large automated rewrites of upstream/localized strings.
