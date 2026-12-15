# LastGram public supporter directory

Optional cosmetic badges. No donations, payments, accounts, privileged flags, backend, or Firebase changes are introduced.

The maintainer must generate and protect a separate RSA signing key (never use the APK key). Only the public DER key is installed in the app. Until then the directory is disabled, no request is made, and no users receive a badge. The GitHub path is fixed to `supporters/registry.bin` on the dedicated `supporters-registry` branch; registry updates do not trigger the Android build. Refresh is explicitly user initiated; a local signed cache is checked on app initialization. Use increasing revisions and 1–90 day validity; publish an empty higher-revision registry to revoke all entries. Devices which do not refresh may display old valid entries until expiry. No individual lookup requests are sent, although GitHub receives normal HTTP connection metadata.

Example local maintainer commands (keep the private directory outside any repository):
```sh
umask 077
mkdir -p "$HOME/.lastgram-supporters"
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$HOME/.lastgram-supporters/private.pem"
openssl pkey -in "$HOME/.lastgram-supporters/private.pem" -pubout -outform DER -out "$HOME/.lastgram-supporters/supporters-public.der"
```
Add only `supporters-public.der` to `TMessagesProj/src/main/assets/lastgram/` in an approved source commit. Keep the private key offline, never in chat, GitHub, the APK, or a workflow log. Key rotation requires an app update.

Maintain an offline JSON list containing only users who explicitly consent to a public association with their numeric Telegram ID and role. Each record has `user_id`, `role` (SUPPORTER/FOUNDING/CONTRIBUTOR/DEVELOPER), and `number` (0 for none; nonzero only for supporter/founding). An optional `document_id` overrides the maintainer-selected default artwork. Use strings for IDs to avoid JSON precision loss. The registry is public, not private. The maintainer-signed revision 1 has four recipients and is published on the dedicated registry branch.

| Role | Default Telegram custom emoji document ID |
| --- | --- |
| DEVELOPER | 5839389161424953557 |
| CONTRIBUTOR | 5838966991909560657 |
| SUPPORTER | 5838989016501855229 |
| FOUNDING | 5839028710589604437 |

The maintainer supplied these IDs. Actual emoji availability and rendering require Telegram/device verification. The defaults are applied at signing time, so future artwork changes do not require an APK rebuild.

```sh
python3 Tools/sign_supporters.py --entries "$HOME/.lastgram-supporters/entries.json" --key "$HOME/.lastgram-supporters/private.pem" --revision 1 --days 30 --out /tmp/registry.bin
```
Review and verify the binary against the pinned public key, then publish it as `supporters/registry.bin` on `supporters-registry` after approval. Use a new output filename and increment the revision for each update. No auto-publication is implemented. An empty JSON list is valid.
