# Local peer lookup (13.2.6 candidate)

Base: runtime candidate 9a92da1c232b0aebd7fc59a5d4ce39d0176d06af.

Preserve existing in-memory lookup. On a miss, read the current account's existing Telegram peer database on its storage queue, then deliver on the UI thread. Prefer a newer in-memory entry if one arrived during the read. Restore full stored users with a usable access hash (or self) and full stored chats with the required channel hash. Unknown IDs remain unresolved; no third-party bot, network lookup, new database, permission or dependency is introduced. User cancellation and account identity changes suppress stale results. Official username resolution and general inline bots are unchanged.

Registration-date lookup already uses Telegram's registration month when available and a bundled offline estimate otherwise, since inherited badge and bot routes are disabled. No changes to its implementation, the bundled dataset, billing, Firebase, cloud storage, Retrospect or runtime candidate in this patch.

Focused standalone Java 21 stub harness executed on 2026-12-15 using copies of the modified method bodies and simulated queues/controllers passed 20 checks: memory/disk hits, asynchronous delivery, unknown/invalid IDs, missing access hashes, minimal peers, self, cancellation before/after read, cancellation handle, account identity changes before/after read, newer cache entries, inactive accounts, basic groups and channels. This is not an Android compilation or device test. Source-reviewed the existing MessagesStorage storage-queue access and MessagesController cache insertion methods.

Before merging: compile both Lite ARM variants; check known cached and disk-only users, basic groups and channels, invalid and unknown IDs, cancellation, logout/account change, fresh and upgrade installs. Confirm no inherited search bot traffic. Device and Android build validation pending. Expected version codes 73071/73075, subject to APK verification.
