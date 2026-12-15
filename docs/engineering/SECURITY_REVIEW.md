# LastGram privacy and security review (13.2.10)

Base: 13.2.9 candidate df4373bb8b34d42f82a8ba17550b172aec67b33f. No blanket permission removals, dependency churn, performance tuning, or backend change.

## Confirmed source findings and changes

- AI REST backend formerly recognized providers by URL substring (including path/query or unrelated host). Gemini and Perplexity branches could then replace a user's configured destination with their built-in endpoint. Exact HTTP(S) host classification now gates provider-specific behavior; user-info, malformed URLs and lookalike hosts cannot trigger a built-in rewrite. Preserve ordinary custom endpoints and existing provider-specific parameters. Host tests cover four supported providers and negative cases.
- AI REST logs formerly included raw provider error bodies and URLs; remove these and raw image-path logging. Retain HTTP status, exception class and non-content diagnostics; user-facing provider errors and fallback behavior remain unchanged. Remove two custom widget network exception payloads and backup validation's raw key/value log.
- AI request headers used exteraGram name/referrer; use LastGram name and repository URL. This is identity metadata, not an additional request.
- Manifest SMS Retriever receiver formerly accepted broadcasts without the Google sender permission. Restrict the receiver with android:permission, not uses-permission, and handle missing extras. Google's documented mechanism is available in Google Play services 19.8.31 and later. Test SMS autofill with current Play services and manual code entry; very old services may lose autofill. Reference: https://developers.google.com/identity/sms-retriever/user-consent/request and https://developers.google.com/android/reference/com/google/android/gms/auth/api/phone/SmsRetriever.

- Four internal foreground services (VideoEncodingService, StoryUploadingService, ImportingService and LocationSharingService) have no exported intent-filter contract and return null from onBind. Source inventory and direct callers confirm explicit in-app starts via VideoEncodingService.start/MediaController, StoriesController.startForeground, SendMessagesHelper history/sticker imports and LocationController.startService. Set exported=false; keep enabled, service types, lifecycle and all legitimate in-app callers unchanged. Test video conversion, story upload, sticker/history import and live location. Source review cannot rule out undocumented third-party explicit callers; no public contract found. Keep media-browser, calls, FCM, account/contacts and car integrations unchanged.

- AI REST and user-defined custom widgets now reject cross-origin redirect responses before OkHttp follows them. Same scheme, host, effective port and URL user-info are required; same-origin path redirects remain supported. No shared client, Telegram networking, browser or other feature is changed. This prevents replay of prompts, headers, request bodies or location-bearing widget requests to a different origin. Users with redirecting endpoints must configure the final URL directly. Explicit HTTP endpoints remain supported as before; this is not a blanket TLS policy. Focused pure-Java origin tests are not a live OkHttp integration test.

- Settings backup imports previously replaced custom widget definitions while keeping the local secret map keyed only by ID. Import now retains credentials only for unchanged HTTP request signatures (including URL, method, headers, body and declared secret names) on the same ID, and writes definitions and retained credentials in the same preference transaction. Changed or removed requests cannot inherit old secrets; users must re-enter credentials for changed requests. No credentials are added to backups. Ordinary unchanged restore retains them. The existing explicit widget editor and separate import flow are unchanged. Also suppress raw parsing errors for AI configuration, widget definitions/secrets and backup values.

## Retain / investigate before changing

| Area | Evidence and decision |
| --- | --- |
| Cleartext | App-wide enabled; Telegram browser, user HTTP endpoints, local AI/widget servers may depend on it. No blanket denial. Review origin/redirect handling per feature. |
| Exported services | Four internal media/upload/location services are now private after caller review. Remaining exported services and integrations require individual contract review; inspect merged Lite manifest and test external callers. |
| Android backup | BackupAgent explicitly backs up saved_tokens and saved_tokens_login for recovery. Do not remove without recovery analysis; inspect Android 12+ device transfer behavior separately. |
| AI credentials | Service.key is serialized in private aiConfig preferences; not Android Keystore encryption. Base64 helpers are not encryption. Standard backup allowlist excludes services/history; Cloud Settings excludes those and AI roles. Do not migrate secrets without key lifecycle, rollback and device transfer tests. |
| Custom widgets | Dedicated secrets store is not on either backup allowlist, but literal secrets in user URLs/headers/payloads can be part of normal exported widget definitions. Cross-origin redirects are now blocked; imported definitions and literal credentials in exports still need targeted review. |
| Telemetry | Removed direct Firebase analytics/crashlytics/config dependencies earlier; source references and manifest opt-outs are not a resolved runtime graph or DEX audit. Preserve FCM, phone-number verification, App Indexing and billing. |
| Supporter directory | No additional identifier upload, signed registry, explicit refresh. Independently verified supplied revision 1 RSA-3072 signature and documented key/registry SHA-256 values using Python cryptography. No new requests or registry changes. |
| Logs | Targeted AI, backup and widget log fixes are not an exhaustive audit of Telegram logs or third-party libraries. |
| Network | Literal URL inventory is not traffic evidence. Review native, dynamic and user-selected destinations and capture traffic on a controlled test device. |

## Verification

Initial isolated audit run 49510977944 completed successfully in 22 seconds at 2190ac71 plus audit workflow. 20 ProviderHost checks, 20 SnapshotFileIdentity checks, resource XML/format-argument validation, and inventory of 2,894 checked-out Java/Kotlin/XML files. Zero matches for the specific Firebase implementation-name patterns (not proof of resolved SDK absence); two exteragram.app literal host matches remain to classify. The service boundary change follows that audit and needs its own source assertion and device tests.

Run Tools/audit_lastgram.py for a repeatable source inventory. It prints manifest boundary names/actions, literal hosts (not URL paths/query strings), candidate telemetry references and caller paths. It does not prove reachability or security. Run the Java ProviderHostTest and SnapshotFileIdentityTest with the JDK; build both Lite ABIs on the normal release workflow after source review. For 13.2.10, expect codes 73111/73115.

Device acceptance: AI generation for configured custom endpoint and official provider, provider error/fallback, image input, settings export/import, widget requests, SMS auto-fill and manual login with a secondary account, cloud snapshot restore and badges. Do not log out the primary account to test login. Verify resolved runtime dependencies and APK contents before claiming telemetry elimination. No objective performance claims.
