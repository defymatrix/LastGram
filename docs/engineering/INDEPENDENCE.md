# LastGram independence update (13.2.4 candidate)

Baseline: verified identity preview, commit 680e192. This is a staged runtime-disconnection patch, not a claim that all upstream dependencies have been removed.

## Behavior
- Inherited Telegram-channel config and searches are disconnected. Former cached remote values are ignored; existing call sites use local defaults. Web ad blocking remains available under its existing preference and filter loading is deferred until browser use.
- Upstream bot API, bot cloud storage, unknown numeric peer lookup through external bots, supporter badges, and donation flows are disabled. Cached known peers, ordinary Telegram messaging, official username resolution, and local registration-date estimation remain. External live now-playing profile sharing is unavailable; Telegram saved music remains.
- Manual update actions open LastGram's GitHub Releases. Legacy update responses and persisted update metadata are rejected. This patch does not add automatic APK download or installation. Android's normal signature checks apply to manually installed updates.
- Analytics is deactivated in the manifest; Crashlytics defaults off and both runtime collection setters are hardcoded false. User-facing toggles are removed. SDK dependencies still exist pending full call-site and merged-manifest audit, so do not claim complete removal or zero pre-init traffic on upgrades with previously enabled SDK settings.
- The obsolete API periodic worker is cancelled at application initialization and is not rescheduled. Inactive API model and database types remain for compatibility pending further review.
- AI HTTP requests use system DNS rather than the inherited third-party DoH endpoint. Optional AI requests, browser filter downloads, and other explicit user-facing integrations remain.
- The settings header no longer advertises upstream branding. Source attribution is in the separate Open-source notices dialog.
- The candidate version advances to 13.2.4 (base 7305; expected ARMv7 73051, ARM64 73055). Application ID and signing unchanged.

## Verification before merging or release
- Check compilation and merged manifest, including transitive Firebase components and push delivery.
- Verify both APK signatures, ABI, package and version codes; install in place over the verified 13.2.3 preview.
- On a real device, check startup, login, existing sessions, chats, contacts, calls, media, background notifications, proxies, preferences, manual Releases navigation and absence of obsolete branding in the main settings screen.
- Capture traffic on fresh install and upgrade, foreground and background. Confirm no requests to inherited remote channel or bots, analytics/crash endpoints, or inherited DoH resolver. Confirm optional services are initiated only in appropriate user flows.
- Check migrated cached update state and absence of api_sync_work; verify old bot lookups fail safely.
- Retain necessary Firebase components and existing telemetry opt-outs. Review other dependencies, permissions and additional endpoints only where a concrete privacy, independence or compatibility requirement justifies a change. Static inspection is not runtime proof.

## Follow-up: cloud storage and Retrospect (2026-12-15)
- Reviewed the 13.2.6 candidate, including the former BotCloudStorage transport in PR #2 and 96 Java/Kotlin files in the API, network, backup, preferences, icons, now-playing, ad-block and plugin-related paths present in the fork namespace. The only matches for BotCloudStorage, getStorageValues and saveStorageValue in those files were within BotCloudStorage itself. GitHub indexed search returned incomplete results; this is a targeted audit, not a repository-wide proof of no consumers.
- BotCloudStorage formerly sent key/value payloads to an upstream bot using Telegram's custom web-view method. Its current invoke implementation only posts a null callback on the UI thread; reads report unavailable and writes report failure. Leave the compatibility class inert; do not add an independent backend or silently substitute local persistence for cloud sync without an identified consumer and its requirements.
- Existing settings export is separate: PreferencesUtils.exportSettings writes a local backup file and opens Telegram's ShareAlert; BackupBottomSheet imports a file. Keep that path, Telegram Saved Messages, ordinary cloud chats/media, and the official bot-storage implementation unchanged.
- No Retrospect-named implementation was located in the inspected Java source trees, targeted source files, English extera.xml or strings.xml, or main/other preference screens. Its identity and reachability remain unverified; no removal or replacement is justified by this review.
- No runtime code changes for these two review items in 13.2.6. See the later audit correction in TELEMETRY_AND_SERVICES.md: a broader source scan located FolderRoles and SupporterWelcomeController as actual consumers of the inert facade.
