# Maintaining LastGram across upstream updates

LastGram is based on exteraGram, itself based on Telegram Android. Preserve attribution and compatibility; do not treat it as a new app architecture. The existing import's exact upstream ancestry must be established before the first upstream update; do not invent an upstream SHA. Record the actual upstream tag/commit and submodule pins.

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

## UI text rules

Use native Telegram wording and existing resource IDs where the meaning matches. Short action labels, sentence-case explanations, no sales language, no repeated title, no unnecessary technical details. Preserve safety disclosures and format arguments. New text in English is the fallback; translated resources need review when changed. Avoid large automated rewrites of upstream/localized strings.
