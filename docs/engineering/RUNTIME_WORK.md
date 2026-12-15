# Runtime work reduction — 13.2.5 candidate (historical)

**Reverted for the 13.2.10 stable baseline.** Upstream proxy polling, isolated widget prewarming and preference-gated adblock preload are restored. These changes had no measured benefit that justified maintaining a divergent runtime path. See STABLE_BASELINE.md.

Base: 13.2.4 independence preview, a27febbe6f301a30fb14ec4aaaab1cd8b7afd331.

## Changes
- Proxy ping controller observes the existing mainconfig proxy_enabled preference. It cancels its pending callback when disabled and re-arms the original ten-second cadence when enabled. Polling remains armed while the enabled proxy is loading, so it can recover when SharedConfig.currentProxy becomes available. Native ping handling and notification delivery are unchanged. The listener is held by the process-lifetime singleton. The preference file matches MessagesController account 0 and native connection initialization. No new settings, jobs or services.
- Stop unconditional isolated HTML widget engine prewarming three seconds after postInitApplication. WidgetSandboxSession.start still gates widget creation and uses WidgetRemoteEngine.create, whose binding, reference counting, death recovery and 30-second idle unbind paths already exist. The engine remains isolated. First-widget latency can increase; the device-specific RAM and startup benefit is not yet measured.
- Retain all Firebase dependencies and the independence candidate's Analytics/Crashlytics collection opt-out. Retain Firebase messaging and authentication paths. Do not conflate disabling telemetry with removal of the Firebase platform. Early process-start traffic is not independently verified.
- Keep billing initialization: BuildVars.useInvoiceBilling() returns true, so BillingController.startConnection only loads currency exponent metadata in this configuration and does not initiate Google Play Billing. Keep account initialization, heap policy, native libraries, permissions, and caches unchanged pending measurements.

## Checks
Standalone javac harness with Android/Telegram stubs compiled the new ProxyPingController source and passed nine scenarios: disabled cold start/idempotent init, enabling, delayed proxy availability, successful native ping and reschedule, unavailable ping, cancellation on disable, re-enable/unrelated setting, preference clear, enabled cold start. This is a scheduler behavior test, not Android instrumentation. Source-inspected widget creation, binding and idle-unbind paths. No measured runtime or APK size benefit claimed.

## Device acceptance
Install over 13.2.4 without uninstalling; verify package and signatures, notification delivery, login/session preservation, calls and media. Check SOCKS/MTProto/Web proxy enable, disable, selection, auto-disable/restore (Wi-Fi/mobile/VPN), rotation and ping status. Verify widget first render, interactions, opening/closing repeatedly, engine recovery and widget latency. Compare process list/PSS and cold startup on the same device with the previous build. No proxy-disabled periodic ping callback should remain; no widget process should start solely because the client was launched. Check actual traffic for disabled telemetry. Expected split version codes 73061/73065. 
