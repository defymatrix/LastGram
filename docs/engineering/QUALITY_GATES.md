# Engineering Quality Gates

LastGram is an Android messaging client, not a playground for unrelated experiments. Changes must fit the existing architecture and meet the same reliability, security, performance, and maintenance standard as the surrounding code.

## Design rules

- Preserve the existing messaging, calling, notification, media, account, and data-migration behavior unless a change explicitly targets it.
- Prefer the smallest complete implementation that solves the problem. Do not add a framework, service, abstraction, dependency, or setting for a one-off need.
- Reuse established project patterns. New code should look and behave like code maintained by the project, not like a separate demo app pasted into it.
- Keep changes focused. Avoid drive-by refactors of large upstream classes and unrelated formatting churn.
- Do not rename upstream package namespaces casually. Some names are part of persisted component identities, integrations, or compatibility contracts.
- No new backend dependency, telemetry, analytics, or remote service without a documented requirement and clear user-facing behavior.

## Android and runtime rules

- Keep network and disk work off the main thread unless the operation is known to be bounded and required for first-frame rendering.
- Do not add unconditional startup work for optional features. Prefer lazy initialization and explicit feature gates where the existing architecture supports them.
- Every foreground service, receiver, provider, exported component, wake lock, and scheduled job must have a concrete lifecycle and use case.
- Request only permissions needed by shipped functionality. For sensitive permissions, document the feature that uses them and validate the runtime permission flow.
- Treat cleartext traffic, package visibility, overlay access, package installation, media capture, and app backup as security-sensitive settings. Do not loosen them without a documented compatibility reason.
- Optional analytics must remain opt-in. Verify collection behavior from process start, not only after a settings screen is opened.
- Do not tune heap sizes, caches, worker counts, or background scheduling based on intuition. Measure first and record the before/after result.

## Dependencies and APK footprint

- Avoid adding third-party dependencies when Android platform APIs or existing libraries already solve the requirement.
- Before removing a dependency, trace its direct and transitive use across Lite and Full variants, build plugins, manifests, native libraries, and reflective/service-loader paths.
- Check the resulting dependency graph and APK contents. A smaller dependency declaration list is not proof of a smaller or safer APK.
- Keep ABI-specific native libraries out of the opposite architecture's split APK.
- Any dependency or native-library update must include its version, purpose, licensing/source, ABI impact, and build/runtime validation.

## Code quality

- Match the language, nullability, naming, error handling, threading, and lifecycle conventions of the surrounding module.
- Avoid catch-all exception handling that hides a broken invariant. Log or surface failures at the layer that can act on them.
- Avoid mutable global state and hidden initialization order unless required by the existing architecture.
- Make migrations idempotent and backward-compatible. Do not change preference keys, database schemas, component names, or serialized formats without a migration plan.
- Add focused tests for new logic and bug fixes where a suitable test seam exists. Do not add tests that merely duplicate implementation details.

## Verification gates

A change is not complete because it compiles once.

1. Run focused tests or static checks for the modified area.
2. Build the affected flavor and ABI. For release-candidate work, build both Lite ARM splits:
   - `assembleLiteArmv7Release`
   - `assembleLiteArm64Release`
3. Verify package ID `com.lastgram.messenger`, version name/code, APK signatures, common signing certificate, and native ABI contents.
4. Test installation and update behavior on the intended ABI. Split builds must update the existing installation without changing the package ID or signing key.
5. Smoke-test the affected user flow, plus adjacent critical flows such as login, background notifications, calls, and media when relevant.
6. Record measurable performance changes where performance is the reason for the patch.

For the 13.2.2 to 13.2.3 transition, the existing universal APK has version code `73039`. The planned split version codes are `73041` (ARMv7) and `73045` (ARM64); each must be verified from the built APK, not inferred from Gradle configuration alone.

## Branch and release discipline

- Do implementation and audit work on focused `work/*` branches. Keep long-running Android builds independent from unrelated editing.
- The current automatic push workflow covers `main` and `bootstrap/**`; `work/**` branches do not start a build on every push.
- Do not merge work into `main`, retag a release, or replace a published APK without an explicit release decision.
- Keep the last verified release available as the rollback baseline until the replacement build is installed and smoke-tested.
- Review the final diff for unrelated changes, accidental credentials, generated files, and stale documentation before merging.

## Historical static-review queue (not current scope)

These were earlier review items, not an active work queue. Follow [STABLE_BASELINE.md](STABLE_BASELINE.md): only investigate a specific upstream-service independence problem, observed regression or explicitly approved requirement. Preserve upstream defaults otherwise:

- The app manifest enables cleartext traffic, large-heap mode, audio playback capture, legacy external-storage compatibility, and Android backup. Each needs a feature-level justification and a compatibility review before changing it.
- The manifest declares sensitive permissions and multiple exported Android components. Trace each permission and component to its owner, intent filters, access control, and runtime use before altering it.
- Firebase Analytics is configured off by default in the app preferences, but Firebase initialization and collection configuration happen asynchronously during startup. Verify that opt-out is effective from the earliest possible process lifecycle.
- The Lite variant declares a broad set of libraries, including Firebase, Google Play Services, ML Kit, Vosk, billing, Stripe, WebKit, and Media3 modules. Audit variant reachability and APK contents before proposing removals.
- Application startup initializes several account controllers and optional services. Measure cold start and background activity before deferring or removing initialization.

The default decision is to preserve working behavior and investigate first. A change that makes the APK smaller but breaks login, calling, notifications, media, account sync, or data restoration is not an optimization.
