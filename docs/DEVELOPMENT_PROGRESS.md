# Development validation record

## Parallel proxy, subscription and GIF corrections — integration validation pending

The user explicitly authorized parallel implementation, independent review, testing, then an ordinary Latest Release. No merge is authorized. This section supersedes earlier pending-scope notes below.

- Reused the existing proxy screen, subscription worker and rotation controller. Fixed toolbar callback replacement; clipboard HTTP(S) subscription links open the existing subscription editor with the URL prefilled.
- Manual ping, subscription final check and deletion share one bounded four-worker batch. Foreign automatic checks are awaited without dropping entries. A six-minute watchdog finishes once and ignores late results. Direct-route denial/unsupported transport is not a dead-server result and cannot enter deletion evidence. User selection/preferences changing during the operation prevent automatic reconnection. Editing a config while a check runs cannot apply the old config's ping to the new one.
- Manual and refreshed-subscription results select the lowest successfully measured server through the existing lifecycle. Active VPN guard policy remains respected; UI explains when auto-connect is skipped. Subscription refresh preserves saved entries, deduplicates and only adds functionally working candidates up to the existing configured quota. Failed or empty results have explicit summaries. Deletion shows first/second-pass counts and asks confirmation for the twice-failed subset; denial of a direct route aborts deletion.
- V2Ray direct checks use isolated per-test sockets and Android physical-network binding, including physical-network DNS. The pinned Xray dependency receives a small per-token hook; neither the process network nor the active Telegram core is rebound. Android lockdown/no route/DNS denial/native hook absence/zero bound sockets return unavailable. Failed multi-address DNS probes return unavailable conservatively because this patch does not implement full address fallback. Legacy non-V2Ray checks retain the existing checker only when no VPN is active; under VPN they report unsupported direct measurement.
- Raw GIF89a remains in the animated-image path even when the video-style GIF preference is enabled; only animated MP4 qualifies for the video player. Both gallery classification and initial autostart use the same policy. The supplied sample decoded completely using ffmpeg (77 frames, 600x338, 6.16s); no sample media is committed. Runtime authenticated channel playback still needs a phone check.
- Existing ShowDeletedMessages and ForceCopy already default to true and are reused. Received deletion IDs/push updates retain locally received messages with the existing deleted mark. No fabricated actor or separate reliable “partner cleared whole chat” event is introduced. Server-side deletion cannot be prevented. Saved media-copy filenames now include account index to prevent cross-account collisions; old files remain untouched.

Independent review addressed caller-scope mutation/skipped-check false success, progress operation ownership, native fd ownership, VPN/DNS route leakage, unavailable-vs-dead semantics, stale selection/config edits, one-shot callbacks and synchronous checker failures.

Local validation: Java syntax parsing, shell syntax, Python AST, diff whitespace and pinned native patch-anchor dry-run passed. The local Gradle distribution could not be downloaded; there is no local Go compiler (the installed `go` is an unrelated game). Actual Go helper tests, gomobile AAR build, Android compilation, regression XML results, signature verification and emulator launch smoke must pass in CI before publication. Final results, source/run IDs and APK checksums will be recorded after that validation. Device-dependent acceptance remains separate from CI.

---

## Latest requested corrections — published ordinary Release

Source: `31f3a0702a83c3c0ca0424ab6dc1d0b8fde12c81`.
Build: https://github.com/mostafagl/Nagram/actions/runs/43123540262.
Publisher: https://github.com/mostafagl/Nagram/actions/runs/43123533796.

The user explicitly requested an ordinary Latest Release, not a pre-release. Publication is gated on all three native jobs and the Gradle job (focused regression tests, optimized APK assembly, signature checks and emulator launch smoke) completing successfully. No merge is authorized.

Current validation: PASSED for the release build checks. Native builds for all three ABIs, Java/Kotlin compilation, `testReleaseUnitTest`, `assembleRelease`, APK signatures and emulator launch smoke all passed. The build log explicitly confirms `minifyReleaseWithR8`; resource shrinking is enabled in the release configuration.

Test XML from artifact `13903600784` was downloaded, its ZIP SHA-256 verified (`6232f2fd8c3935e8084b4c925cb9e1389a1f3ea0b74ca879937ff779bacfec81`) and inspected:

| Regression class | Passed | Failures/errors/skips |
| --- | ---: | ---: |
| AyuGhostUtilsTest | 3 | 0 |
| ContactChangesTest | 2 | 0 |
| LocalLastSeenTest | 2 | 0 |
| ProxyRotationHealthTest | 2 | 0 |
| V2RaySubscriptionNamesTest | 1 | 0 |
| Total | 10 | 0 |

APK artifact: `13902463450`, ZIP SHA-256 `5914d90e1029b10889cc96a47e9cb07025ba0ee53cc1517d193add3d8e1fb69e`. Publisher independently verified that artifact digest, APK signatures and the absence of a debuggable application flag. Expected signing certificate SHA-256: `3b76c1cdce57941b2b24a5973fedf787c8af82956f32e7f1b44c0663fe78d9ab`.
Release: https://github.com/mostafagl/Nagram/releases/tag/build-1794441705607 . Confirmed through `/releases/latest`: `draft=false`, `prerelease=false`, target source `31f3a0702a83c3c0ca0424ab6dc1d0b8fde12c81`. Publisher run `43123533796` succeeded. The release uses the existing `build-<timestamp>` updater format and includes `build_timestamp.txt` plus checksums. No merge was performed.

| APK | Bytes | SHA-256 |
| --- | ---: | --- |
| Parvagram-arm64-v8a.apk | 64,488,908 | `3c178902995a6b22541685589f39a5256738b092b337ad2373f07703ec4a1844` |
| Parvagram-armeabi-v7a.apk | 63,298,726 | `c72b3e770f2987bcf331411fd1ad59931bd842214337facaeb97a1e52130e339` |
| Parvagram-x86_64.apk | 66,160,899 | `23ce19f7b1df3749ba9452637d75a325f3c44d676121f9683c85d665216c2263` |

The broader inherited authenticated emulator suite is separate from the release launch smoke. Its account-dependent results are not claimed as acceptance of the requested touch/Telegram-account scenarios.

### Resulting behavior

- Main filter tabs (including Users with All hidden) expose the existing archive row/pull animation. The gesture follows the existing Telegram parallax, quick pulls use the distance threshold, and cancelled gestures snap back. Short-list scroll range and pinned-chat reordering remain supported.
- Proxy toolbar: refresh updates all saved subscriptions through the existing cancellable workflow; if there are no subscriptions, it opens their management screen. Ping uses the existing checker and does not duplicate checks already running. Unset sort preference defaults to ascending ping; explicit existing sort choices are preserved. Results re-sort with a 200 ms debounce.
- One-link-per-line subscription names preserve unescaped spaces after # for plain and base64 bodies. The generic V2Ray suffix is removed from titles. Update the subscription after installing to recover previously truncated names. The existing protection against replacing an active config remains: its saved link/name is refreshed after switching away and updating again.
- Typing/message/activity timelines and outgoing read-watermark history are removed from collection and navigation. Old history preferences are cleared on access. The original approximate latest observed timestamp and real profile/photo changes remain.
- Nagram-branded launcher variants are hidden. Existing enabled legacy aliases migrate to the Parvagram default; manifest aliases remain for upgrade compatibility.

### Commits for this request

- `c88e3bf9`: archive pull in filters, proxy names/controls, activity/read-history removal, launcher selection cleanup, targeted regression coverage and optimized CI build.
- `ab56fa7d`: short-list archive range and CI concurrency policy.
- `d7eaecc4`: gated stable publisher.
- `a9760454`: prevent publishing-only commits from cancelling their source build; validate the exact source.
- `31f3a070`: preserve pinned-chat reordering for presentation copies.

Earlier CI attempts were cancelled when a newer source superseded them. A publishing-only commit initially retriggered the PR build under the concurrency policy; that orchestration error was corrected. No cancelled build was released. Local Gradle failed before configuration because its distribution download had no network route. Java syntax checks and git diff --check passed; Android test/build results come from the final CI run above.

### Files changed for this request

- `.github/workflows/pr.yml`
- `.github/workflows/publish-validated-preview.yml`
- `TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Adapters/DialogsAdapter.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/AppIconsSelectorCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/Premium/PremiumAppIconsPreviewView.java`
- `TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/LauncherIconController.java`
- `TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/V2RaySubscriptionsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/utils/proxy/V2RaySubscriptions.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/helpers/LocalLastSeen.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/settings/ContactChangesActivity.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/settings/ParvaSecuritySettingsActivity.java`
- `TMessagesProj/src/test/java/org/telegram/utils/proxy/V2RaySubscriptionNamesTest.java`
- `TMessagesProj/src/test/java/tw/nekomimi/nekogram/helpers/LocalLastSeenTest.java`
- `docs/DEVELOPMENT_PROGRESS.md`

### Remaining device acceptance

- Filtered-tab archive drag on a signed-in phone: RTL, short/long lists, gesture cancellation, fast pull, switching tabs and moving pinned chats.
- Toolbar refresh/ping on a real subscription/network, lowest-ping ordering, active-config name refresh after switching away, and VPN transitions.
- Launcher migration on the phone's OEM launcher.
- Sender-side voice/round-video listened markers with a second account while ghost mode is enabled, including autoplay and secret chats.

The inherited emulator account login previously failed with Wrong code; green wrapper-job status alone is not evidence that authenticated UI scenarios passed.

---

## Historical validation: previous preview (superseded by the corrections below)

Implementation is available for device review. CI-verifiable checks below passed; full real-device/two-account acceptance is still pending. This is a development artifact, not a stable release.

- Validated source commit: `18cf10a431a8586246086fe7757309a5ca35e209`.
- Final CI: https://github.com/mostafagl/Nagram/actions/runs/42932183104.
- APK bundle (arm64-v8a, armeabi-v7a, x86_64): https://github.com/mostafagl/Nagram/actions/runs/42932183104/artifacts/13816863034.
- Exact arm64 file: `Parvagram-dev-arm64-18cf10a4.apk`; 80,650,135 bytes.
- Arm64 APK SHA-256: `dd2045160677f51fa8e8cce7cd48b4d97dc7794fae514b55c0ce6bb29c67231a`.
- Draft PR: https://github.com/mostafagl/Nagram/pull/2. No merge or release performed.

| Validation | Result |
| --- | --- |
| Java/Kotlin compilation and development APK assembly | Passed |
| Native artifacts for three ABIs | Existing cache restored successfully |
| All APK signatures against expected application certificate | Passed |
| Ghost receipt policy regression tests | 3 passed |
| Contact migration/archive cleanup regression tests | 2 passed |
| Observed activity/read-watermark regression tests | 3 passed |
| Proxy health regression tests | 2 passed |
| Total targeted unit tests | 10 passed; 0 failed, 0 errors, 0 skipped |
| Emulator launch/process/crash smoke check | Passed |
| Broader inherited emulator UI suite | Finished; workflow job is green, but its own summary reports login-dependent failures (see below) |
| Real-device/two-account feature acceptance | Pending; checklist below |

The final test XML was retrieved from artifact `13818185152` and inspected. The final smoke step and signature steps completed successfully. CI release and screenshot-publication steps are disabled for this branch. Later documentation-only commits do not alter the APK source.


Target: `feature/contact-activity-smart-proxy-voice-ghost`; initial head `0a9d757647abc67b5543964f8051ac74369a7032`.

## Initial audit

- Read `docs/DEVELOPMENT_RULES.md`; no `AGENTS.md` exists in the checked-out repository.
- Reviewed the preceding 12 commits, including the initial voice guard and both contact timeline changes.
- Existing owners: `ContactChanges` (snapshot/event persistence and timeline), `LocalLastSeen` (latest observed timestamp), `ProxyRotationController` (rotation), `V2RayTransport` (core), `AyuGhostUtils` (receipt permits).
- Main branch is 56 commits behind the initial target branch. No upstream merge or release is requested.
- CI automatically published pre-releases and screenshot commits: disabled both for this development branch before invoking CI.

## Stage 1: ghost voice receipts

Commit: `5c7801abb743cc437089f09bbc538f069eada7b5`.

- Guard content-read mutations and timed-media task creation, plus secret-chat receipt generation.
- Separate a non-consuming policy peek from actual transport permission consumption; unrelated RPCs no longer consume a one-shot read permit.
- Include encrypted read history in the transport gate. Normal mode retains upstream behavior.
- Added regression tests for permit exhaustion, non-consuming checks, invalid counts and unlimited permits.
- Local Gradle attempt: blocked before configuration by `Network is unreachable` downloading Gradle 8.13. No local Android build claimed.
- CI run: https://github.com/mostafagl/Nagram/actions/runs/42927220112 (pending at stage-2 implementation).
- CI result: `assembleRelease` PASSED (14m 47s). The follow-on unit-test task failed before running tests because the test manifest lacked the main manifest override for MLKit minimum SDK 24. Added the same override to `src/test/AndroidManifest.xml`; app minimum SDK remains 23. Run 42928869271 confirmed that same test-infrastructure failure, not a source compilation failure.
- Required device test: sender-side listened indicator for voice/round video, preview, autoplay, secret chats, timed media and explicit read actions, with ghost toggles before/during playback.
- Extended audit found popup playback directly clearing the local unread flag; guarded that path too. Deferred timed-media callbacks recheck policy when executed, so enabling ghost mode after opening a viewer is respected.
- Local isolated Java check PASSED against the actual `AyuGhostUtils` source (Android/Telegram dependencies stubbed): blocked/default policy, non-consuming UI checks, one-shot consumption, zero/unlimited counts, normal mode, and concurrent one-shot consumption from 20 threads. This is policy verification, not an Android integration or sender-side test.
- While CI was running, remote commits `631f6e34` and `55d9949e` added `AGENTS.md` and `docs/FEATURE_SPEC.md`. Both were read and preserved. The unvalidated activity implementation was set aside locally until preceding phases are validated.
- CI now runs the targeted unit tests before APK packaging for faster feedback. Only this development branch explicitly disables R8/resource shrinking; ordinary release defaults stay optimized. Development APKs retain the existing variant and signing verification and are uploaded as private workflow artifacts, not published as releases.

## Stage 2: profile timeline and received-photo archive

Commit: `9f359b0df004877473aede1b41aac6fbc80afed6`; CI: https://github.com/mostafagl/Nagram/actions/runs/42927716520.

- Extend `ContactChanges`; no parallel observer, timeline store or download worker.
- Preserve legacy snapshots while migrating to JSON (profile text can contain the old separator).
- Record bio changes only after a bio baseline was actually received; retain old/new photo IDs and independent simultaneous photo/block evidence.
- Existing all-contact/selected-contact switch controls capture. Receive visible avatar versions through the existing FileLoader, one at a time; bounded queue, cooldown after failures, deduplication by user/photo ID.
- Copy received photos to app-private account storage; retain at most 500 files / 128 MiB. This archives observed avatars, not hidden photos or deleted versions never received by this client. Oldest files may be evicted by quota.
- Browse retained images from the existing changes screen, globally or for the selected contact.
- Added migration/text-integrity regression test. Local Gradle build/test attempt again blocked downloading Gradle; CI validation required.
- Required device test: initial contact sync, over 256 contacts, simultaneous photo/bio changes, failed downloads/restart, two accounts, archive opening and quota eviction.
- After reading the new feature specification, added independent all-contact archive enable (default on), shared contact-selection controls, per-contact exclusions, configurable days/quota, observed/downloaded/file metadata, image comparison, archive deletion confirmation and account-removal cleanup.
- Archive cancellation invalidates queued/copy completions without cancelling shared FileLoader requests used by the normal UI. Cleanup touches only archive-owned filenames, removes orphan metadata/partial copies and never touches Telegram profile caches.
- Profile events persist provenance; the timeline supports a display type filter. Added quota/retention/file-boundary regression coverage.
- Local isolated test PASSED for the actual extracted Snapshot implementation: legacy/JSON migration, Persian/control-character/newline integrity, unknown/empty bio distinction and malformed input. English/Persian resource XML parsing and diff whitespace checks passed. Android integration remains subject to CI/device verification.
- Local isolated archive-cleanup test PASSED using the actual extracted cleanup implementation: expired-photo deletion, oldest-first quota eviction, partial/orphan cleanup and unrelated-file preservation. Preferences were stubbed; this is not an Android/FileLoader integration test.
- Retrying a failed photo version is bounded by cooldown; a genuinely new photo version bypasses that old-version cooldown. Concurrent queued versions are deduplicated by user/photo identity rather than user alone.

## Stage 3: observed activity and outgoing read watermarks

- Extend `LocalLastSeen` with one bounded 500-event history per account and explicit event provenance. Keep existing latest timestamps; late events cannot move them backwards.
- Record received message, non-cancel typing and Telegram-provided online/offline events. Disabling local last seen stops new collection. No profile visit/chat-entry inference.
- Store cumulative private-dialog read watermarks with the newly covered ID range and device observation time. These do not provide exact per-message reading times; groups and secret-chat per-message receipts are not invented.
- Reuse the contact timeline screen for global/per-person activity history and deletion. Retention, timing limits and provenance are disclosed in English/Persian UI.
- Regression tests cover account separation, late events, disabled collection, read-range boundaries, regressive/duplicate watermarks and bounded retention.
- Local build/test remains blocked before project configuration by the unavailable direct Gradle download. CI build/test queued on commit; sender/account activity and sync replay still require an authenticated device test.
- Activity and read-receipt history have separate views and scoped deletion. Account removal clears both persisted history and cached timestamps. Regression selection includes the existing three targeted test classes; no repeated broad test expansion.

## Stage 4: smart rotation and safe V2Ray handover

- Extend `ProxyRotationController`, keeping its existing switch setting/timeout and existing transport test executor (four V2Ray tests concurrently). No second rotation loop or health worker.
- Session score (lower is better): latency EWMA + 10,000 ms per consecutive failure + bounded recovery-time penalty + missing successful-check/Telegram-connection penalties. A healthy active connection is never replaced for a marginally better ping.
- Fresh successful checks expire after two minutes. Failed candidates receive 30–120 second cooldown; switches are limited to one per 30 seconds. Each round checks at most 25 candidates and has a 60-second coordination deadline; shared in-flight transport tests are not duplicated/cancelled.
- Observe actual Telegram connection recovery and invalidate batches on manual selection, account changes, proxy disable/VPN suspension or connection recovery. All account slots reuse the same controller.
- Start a replacement V2Ray core before retiring the previous core. Rotation validates core startup before changing persisted selection; failed startup leaves the prior transport/selection intact. A later Telegram connectivity failure returns to bounded candidate selection rather than assuming a successful core start proves connectivity.
- Explain automatic switch reason in the existing proxy screen; native status text is no longer logged because it may contain server details. Existing subscription handling is unchanged.
- Essential regression tests cover stability versus a single fast ping, latency smoothing, failure cooldown and actual connection recovery. Android/Xray/VPN/background handover requires device integration testing; no claim of zero packet loss during a successful switch.
- Final review also guards synchronous proxy-test completions while a batch is being assembled. Contact scans compare snapshot fields directly and reuse the per-scan exclusion set instead of serializing JSON/copying settings for every unchanged contact.

## Published development commits

| Area | Commit |
| --- | --- |
| Ghost transport/storage guards | `5c7801abb743cc437089f09bbc538f069eada7b5` |
| Initial photo retention and bio timeline | `9f359b0df004877473aede1b41aac6fbc80afed6` |
| Popup/deferred ghost guard | `f167bc63a3da6e677ee58014cd474fbf92ea5b86` |
| Development build/test pipeline | `90480f15baadb2edb53dc8eef749796995fd6bf3` |
| Complete archive controls/provenance | `82a5176c9281ce9cb775247c09de767abe5989b1` |
| Activity and separate receipt view | `9b2cd82027bf3ed1deb13948d67b32ca3c579b62` |
| Smart rotation and transport handover | `7fe5b11e6962cc622861fcdea682cbfdd7e843f7` |
| Synchronous check handling and scan efficiency | `67e24d280dac447ec43fefbe07ba1e45106a12cc` |
| Timeline navigation and supported test SDK | `81ef78dbdacfb9a39b357181eaec9ba4de7468e0` |
| Bounded avatar file copying / final code | `18cf10a431a8586246086fe7757309a5ca35e209` |

Activity CI: https://github.com/mostafagl/Nagram/actions/runs/42930322551. Smart-proxy CI: https://github.com/mostafagl/Nagram/actions/runs/42930916018. Final results and the APK artifact are recorded at the top of this report.

- Activity build compiled successfully and passed the three ghost policy tests; Robolectric rejected the default target SDK before executing the two Android-context test classes. Those preference/file tests now explicitly use SDK 28 (within the existing supported application range). App compile/target/min SDKs are unchanged.
- Final UI review moved timeline actions into a labelled overflow menu, added direct activity/receipt settings entries, and replaced raw photo-ID display with archived/current image comparison.
- Avatar copying uses bounded standard file streams (also suitable for Android 23–25), rejects empty data and keeps atomic temporary-file replacement.

## Files changed by this development session

The concurrently added repository instructions/specification were preserved and are not counted as implementation authored in this session.

- `.github/workflows/pr.yml`
- `TMessagesProj/build.gradle`
- `TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java`
- `TMessagesProj/src/main/java/org/telegram/messenger/MessagesController.java`
- `TMessagesProj/src/main/java/org/telegram/messenger/ProxyRotationController.java`
- `TMessagesProj/src/main/java/org/telegram/messenger/SecretChatHelper.java`
- `TMessagesProj/src/main/java/org/telegram/messenger/UserConfig.java`
- `TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java`
- `TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/PopupAudioView.java`
- `TMessagesProj/src/main/java/org/telegram/ui/ProxyListActivity.java`
- `TMessagesProj/src/main/java/org/telegram/utils/proxy/V2RayTransport.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/helpers/ContactChanges.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/helpers/LocalLastSeen.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/settings/ContactChangesActivity.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/settings/ParvaSecuritySettingsActivity.java`
- `TMessagesProj/src/main/java/tw/nekomimi/nekogram/utils/AyuGhostUtils.java`
- `TMessagesProj/src/main/res/values-fa-rIR/strings_na.xml`
- `TMessagesProj/src/main/res/values/strings_na.xml`
- `TMessagesProj/src/test/AndroidManifest.xml`
- `TMessagesProj/src/test/java/org/telegram/messenger/ProxyRotationHealthTest.java`
- `TMessagesProj/src/test/java/tw/nekomimi/nekogram/helpers/ContactChangesTest.java`
- `TMessagesProj/src/test/java/tw/nekomimi/nekogram/helpers/LocalLastSeenTest.java`
- `TMessagesProj/src/test/java/tw/nekomimi/nekogram/utils/AyuGhostUtilsTest.java`
- `docs/DEVELOPMENT_PROGRESS.md`

## Device acceptance checklist

- With two real accounts, verify voice/round-video listened receipts in normal playback, preview, popup, replay/autoplay, secret chats and background/foreground. Compare ghost on/off and explicit-read actions. Source/unit tests cannot establish the sender-side result.
- Observe each contact profile field changing once, repeated updates, missing/private fields, account switching/removal, all/selected/excluded photo modes, rapid photo versions, offline/restart/storage-full cases, retention/quota cleanup and current/archived comparison. Only accessible received avatars can be retained.
- Confirm activity provenance against actual received updates, hidden status producing no invented presence, cumulative private-dialog read ranges, repeated/sync-replayed receipts and separate deletion scopes. Receipt observation time is not exact reading time.
- With actual V2Ray configs, test stable connection, failing core startup, Telegram connectivity failure after core startup, cooldown and recovery, manual rotation off, VPN up/down, subscriptions refreshing, backgrounding and account switching. The previous core is preserved on startup failure; successful switching can still briefly interrupt transport.
- No reliable profile-view or silent-chat-entry tracking is implemented or claimed.

## Completed emulator UI run: important distinction

The workflow job completed successfully, but its script summary contains failed scenarios. Test-server login was rejected with `Wrong code`, so peer messaging, chat history, chat preview, Persian settings and font checks were not verified. A green job is not proof those scenarios passed.

The script reports passing app launch, opening/parsing VLESS, Telegram connection through VLESS, proxy-list/ping controls, subscription import with a five-config limit and duplicate skipping, connection notification and process survival after 60 seconds in the background. The single ping check completed with `No response`; this is not evidence of a successful ping. Smart failover and sender-side ghost privacy still require the device/two-account acceptance checklist above. No new APK is needed for this documentation update.


## Requested usability corrections — November 2026

Audit: the existing Telegram pull drawable/scroll handler was limited to the All tab, while the screenshot used a generated Users filter. Subscription parsing stopped at whitespace and cut raw fragment names to a flag. Proxy testing, subscription update progress/cancellation, sorting, and launcher aliases already existed and are reused.

Changes:
- Archive row is copied into eligible main filter views without mutating MessagesController collections; the same gesture/parallax and release animation handles these views. Quick pulls honor the configured distance, cancelled gestures snap back.
- Proxy toolbar exposes subscription refresh and ping-all, ascending ping is the unset preference default, and measured results are coalesced for live sorting. In-flight proxy checks are not duplicated.
- Subscription line fragments preserve full spaced names; proxy titles no longer append a generic V2Ray label. Plain/base64 subscription regression coverage added.
- Removed activity/typing/message/read-watermark history collection and all its UI. Existing history preferences are discarded on access; the original latest observed timestamp and actual profile/photo change archive remain.
- Nagram-branded launcher variants are hidden; enabled legacy aliases migrate to the Parvagram default. Aliases remain declared for safe app updates.
- CI now assembles the optimized, non-debuggable release variant with R8/resource shrinking enabled, using the existing signing identity.

Local validation: Java syntax parse and git diff --check passed. Gradle unit-test attempt could not download Gradle 8.13 (Network is unreachable); no local test pass is claimed. CI results and final stable Release link will be appended after completion.

Real-device checks required: authenticated filtered-tab archive pull (short/long lists, RTL, cancel, tab switches), proxy toolbar actions on a real subscription/VPN, launcher migration on OEM launchers, and existing ghost playback with a second account. No fabricated presence/profile-view detection is included. User explicitly authorized an ordinary Release, not a pre-release; no merge is authorized.

CI orchestration correction: a publishing-only commit initially retriggered the PR build and cancelled its predecessor under the new concurrency policy. No APK was published from that cancelled run. The publishing workflow is now excluded from ordinary PR path triggers, and this combined CI-policy commit explicitly waits for its own complete PR build.

Archive integration audit also covered drag-reordering pinned dialogs: filtered views containing the synthetic archive row return a presentation copy, so reorder now writes to the existing DialogFilter owner collection by dialog identity. This preserves upstream pinned-chat movement rather than mutating a temporary display list.


## Raw GIF playback correction (pending Android validation)

The supplied playback sample is GIF89a, 600x338, 77 frames, 6.16 seconds, 2,786,816 bytes. ffprobe recognized GIF and ffmpeg decoded the entire file without errors. No sample media is committed to the repository.

PhotoViewer treated every GIF as video when takeGIFasVideo was enabled. Both initial player autostart and gallery item classification now use the existing MessageObject.isNewGif() MP4/animated predicate. Raw image/gif remains in the upstream animated image path. This does not force autoplay against the user's existing autoplay preferences or claim support for every video codec. Actual channel download and playback with the original Telegram document metadata must still be checked on an authenticated device.

Previous proxy-toolbar correction: commit 2ed18187, CI 43129732337. Remaining scope is still pending: direct-network measurements under third-party VPN, post-test/update automatic connection, clipboard subscriptions, and full-chat deletion handling. Existing ForceCopy and ShowDeletedMessages settings already default to true; do not add duplicates or claim the server identifies deletion actors. No new release has been published for these corrections.


## Archived chats in folders — November 2026

Audit: `DialogFilter.includesDialog` answered `true` for chats added to a folder by hand (`alwaysShow`) before looking at the chat's archive state, and category folders (Contacts, Groups, ...) excluded archived chats only when the folder's own "exclude archived" option was set. So an archived chat stayed visible in those folders. Tab unread counters (`MessagesStorage.calcUnreadCounters`, two call sites) and the archive pagination in `DialogsActivity` follow the same flag.

Change: new setting `archiveHidesInFolders` (default on, Parvagram > Chats and messages). The ordering decision is extracted to the pure `FolderArchiveRule.decide` (never-show, archived, always-show, exclude-flag) so it can be unit tested without loading `MessagesController`; `includesDialog` calls it and continues with the folder categories only when it returns null. Unread counters and pagination use the same setting. Turning the setting off restores upstream behavior exactly.

Tests: `FolderArchiveRuleTest` (CI list in `pr.yml`). Locally only the pure helper was exercised with `javac` (11 cases passed); the Gradle/JUnit run happens in CI. Not verified on a device: real archive/unarchive in the Contacts folder and a hand-made folder, and the tab badge after toggling the setting.


## Sync with official Telegram Android 13.2.2 — November 2026

Base moved from official 13.0.2 (f32ffeec) to 13.2.2 (21f7d109) by applying the real upstream source diff (`git apply --3way`) and resolving ~305 conflict hunks by hand, not release notes. Version is now 13.2.2 (code 7303 / `verCode` 1256). Official changes taken: ChatMessageCell split into link-preview/poll/transition/accessibility helpers, `ThemeBind` live theming, glass UI (`BlurredBackgroundDrawable`, `LiquidGlassEffect`), `SimpleActionBar`, weak `NotificationCenter` observers, widget engine (`twidget` native target, `WidgetEngineService`, aidl), firebase-pnv, Firebase BoM 34.19.0, minSdk/NDK platform 23, plus the upstream bug/security fixes in the diff. Official removals accepted: old PiP stack (replaced by `PipCoordinator`), `QrActivity` (now `QrShareActivity`), places search in `LocationActivity` (backend gone upstream, not a Parvagram feature), `QuickRepliesSettingsActivity`.

Zero-feature-drop audit: every line Parvagram added over 13.0.2 (71,155 lines, 1,393 files) was checked against the merged tree. 217 lines were not found verbatim; all 217 were read — equivalent official replacements (ThemeBind colour filters, `addWeakObserver`, `SimpleActionBar`, `createActionModeItem` for forward-without-quote), files deleted upstream, or deliberate swaps. The named Parvagram settings (poll vote counts, custom edited text, ID/DC row, name long-press, proxy menu entries) were re-grepped in the merged tree. A second check compared blob hashes: every path Parvagram never touched equals official 13.2.2, except the four new `ChatMessage*` helpers where Parvagram edits were re-applied. Parvagram customizations were re-applied on the new structure (ID/DC row in profile header, hidden stickers/GIFs, lyrics, timed media, ghost mode, proxy toolbar, long-press drag menu, folder-archive rule, OSM maps). Duplicate `VideoEncodingService.onTimeout` collapsed to the official 13.2.2 version (logs, stops foreground, stops the service), a superset of the earlier Parvagram one.

Notification avatar bug (sender has a photo but the notification shows none): root cause is that `NotificationsController` only used the small profile photo if it was already in the file cache (`getPathToAttach(...).exists()`); a sender whose photo was never opened/loaded had no file when the notification was built, and nothing requested it afterwards, so the notification went out without an avatar (official Telegram has the same gap). Fix: `requestAvatarIfMissing` downloads the small photo when absent and refreshes the notification when `fileLoaded` arrives; bounded retry (2 attempts, `fileLoadFailed` tracked) in the pure `NotificationAvatarLoads`; `loadRoundAvatar` catches decode failures and falls back to the initials avatar. Tests: `NotificationAvatarLoadsTest` (5 cases, in the CI test list).

Verification status: nothing here could be compiled locally (no Android SDK/Gradle); only parse-only `javac` and the audit script ran locally. Compile, unit tests, signature check and the emulator smoke test run in CI. Device-only checks still required: profile header ID/DC row and pill buttons, proxy list submenu, notification avatars for never-opened senders (API <28 and >=28), liquid-glass intensity/angle settings (the arrow shader has no angle uniform), "disable glare" on GroupCallActivity/StrokeDrawable rims, MediaActivity status bar on tablets.

CI result for the 13.2.2 sync (run 94, commit d0b8599b, branch ccr-682d1499-q9xkbe): native builds (3 ABIs), `compileReleaseJavaWithJavac`, `testReleaseUnitTest` (focused list incl. `FolderArchiveRuleTest` and `NotificationAvatarLoadsTest`), APK signature verification and the emulator launch smoke test all passed; prerelease `build-1795787282749` was published automatically (not Latest). Fixes needed along the way: nested QuickJS submodule fetch (twidget CMake), `BuildConfig.DEBUG_*` -> `BuildVars.DEBUG_*`, missing `LocationController`/menu API usage, and `libtwidget.so` was not packaged by `bin/libs/native.sh` (the first smoke test crashed the widget process with "libtwidget is missing").

Still not verified: on the x86_64 emulator (ARM-translated APK) the isolated `:widgets` process (`WidgetEngineService`, official 13.2.2 widget engine) starts and dies within ~1 s and is restarted with backoff, with no Java exception in the log. The main app keeps running and the smoke test passes. Whether this is an emulator/ARM-translation artifact (the engine installs a seccomp filter) or also happens on real phones must be checked on a device; it only affects official widget messages, not Parvagram features.

Update path (run 96, commit 69040c21): the smoke test now installs the latest published release (`build-1794441705607`, versionCode 1255), launches it so it writes data, then installs this build (1256) over it with `adb install -r`. Both installs returned `Success` and the updated app launched with no FATAL/ANR/native crash; the emulator UI test also passed. This proves the APK is a valid in-place update; a "not installed" error on a real phone (reported on a POCO X7 Pro / HyperOS) is therefore a device-side refusal or an incomplete download and still needs the exact on-device error text.

## Keep screen on, V2Ray Telegram ping, lighter telemetry — November 2026

- Keep screen on (Parvagram › Chats & messages › Appearance, off by default): `KeepScreenOn` sets `keepScreenOn` on the activity content view, applied on toggle and in `LaunchActivity.onResume`. The window's `FLAG_KEEP_SCREEN_ON` is not used because PhotoViewer, InstantCameraView, EmbedBottomSheet and SecretMediaViewer clear it. Test: `KeepScreenOnTest` (Robolectric). Device-only: that the screen really stays on and times out in the background.
- V2Ray "pings but never connects": root cause found in code. The V2Ray ping was an HTTP request to `www.gstatic.com` through the server, which proves the server answers, not that it reaches Telegram (Google is reachable inside Iran; relay or filtered servers can carry web traffic and not Telegram). Subscription refresh, manual checks and rotation used the same signal, so such configs were kept and chosen as "working". The ping is now a real Telegram exchange: an isolated temporary core, SOCKS5 IPv4 CONNECT to DC 2 (DC 4 fallback) on 443, unencrypted `req_pq_multi` over the intermediate transport, success only for `resPQ` echoing our nonce. It needs no auth key (works on a fresh install, unlike tgnet's proxy check). Under a VPN the physical-network HTTP test is kept (a check must not run through the VPN), so there it still only proves the server answers.
- Also while routed through the core, tgnet uses IPv4 DC addresses unless the user chose an IP strategy (`V2RayTransport.forcesIpv4`), because the remote server dials the DC and on IPv6-only/464XLAT networks tgnet could pick IPv6 DC literals. This is a hardening, not a proven cause.
- Tests: `V2RayTelegramProbeTest` (fake SOCKS5+DC for success, wrong nonce, SOCKS refusal, transport error, timeout, closed port; IPv4 policy table; and a real DC probe through an in-test SOCKS5 relay when `PARVA_NETWORK_TESTS=1`, set in CI). Locally only the probe logic ran in a plain-JVM harness (8 passed); Robolectric/Gradle results come from CI. Not verifiable in CI: the user's actual configs and the full Xray + Telegram connection on a phone.
- Size review (arm64 APK 62.9 MB compressed): dex 14.9 (Telegram UI/messenger ≈ 50% of bytecode), Xray core `libgojni.so` 11.5, `libtmessages` 10.1, res 7.8, MapLibre (OSM maps) 4.4, emoji pack 3.5, official widget engine 2.4 + 0.75 sandbox assets. Trimming Xray to the protocols Parvagram builds was measured: 11.43 → 11.35 MB compressed (the JSON config loader links every protocol), not worth a patched build. Everything else large is a feature. Change made: Sentry performance tracing off (bytecode instrumentation of DB/file/OkHttp calls and sample rate 1.0 → 0); crash/ANR reports and their setting unchanged. Runtime gain not measured.
- Sentry removed entirely at the user's request (Nagram's DSN received crash/ANR/tombstone reports by default): Gradle plugin and its auto-installed SDK (incl. `libsentry.so`), `AnalyticsHelper`, the `io.sentry.auto-init` manifest entry, the `SentryAnalytics` config, its settings row and strings. The app's uncaught-exception logging is unchanged apart from no longer forwarding to Sentry. Firebase Crashlytics (part of the official Telegram build, Firebase project shared with FCM push) is untouched.
- Branding: the visible "N-Config" label is now "Parvagram settings" (English) / «تنظیمات پرواگرام» (Persian, already so) and "Parvagram" in other languages; the diagnostics text and README name Parvagram. Code identifiers, package names, preference keys and drawable names that still contain "nagram"/"neko" are internal and unchanged (renaming preference keys would reset users' settings). The licence/attribution notices required by GPLv3 and BRANDING.md stay.

## Sync with official Telegram Android 13.3.1 and phase-1 report items — November 2026

Base moved from official 13.2.2 (21f7d109) to 13.3.1 (5fc363df) by applying the real upstream diff (`git apply --3way`, 287 files). 13 files conflicted (26 hunks), resolved by hand keeping every Parvagram change: UpdateHelper in FileRefController plus the new `speech_model` file reference; MapLibre provider adapted to `IMarker.setRotation(float)` (Parvagram keeps the `Resources` icon overloads); folder archive rule moved into the new `includesDialog(..., ignoreRead)`; Parvagram's custom side-menu kept (upstream's new Contacts/Calls items not added); `LaunchActivity.isActive()` and `BuildVars.DEBUG_PRIVATE_VERSION` used where upstream code expected its own names. New upstream native parts: prebuilt `tinyasr`/`tinylid` (on-device dictation) and submodules `jni/tinyasr`, `jni/tinylid`. Version 13.3.1, `verCode` 1257.

Chat input (user request): the record button is Telegram's voice/round-video button again. The old 3-dot record menu path is removed from the record button only (`useChatAttachMediaMenu` checks on the record button, its click listener and colours); the 3-dot menu on the attach button while typing (sign, translate, Chinese conversion, replace, link preview) is kept, including upstream's new attach-hide animation wrapped in the same `useChatAttachMediaMenu` branch as before, so "disable link preview" now lives there only. Long video messages: new option `longVideoMessages` (`RoundVideoLimit`, default off) raises the round-video limit from 60 s to 10 min in the record timer, the audio encoder cut-off and the progress rings. Whether Telegram servers accept video notes longer than a minute was not verified (needs a real account).

Report items implemented:
- V2Ray local SOCKS5 port now requires per-process random credentials (`V2RayTransport.LOCAL_USER/LOCAL_PASSWORD`, Xray inbound `auth: password`). tgnet and the Telegram probe (RFC 1929) use them. HTTP downloads (subscriptions, app update) go through their own short-lived open core instead (`startTemporaryForHttp` / `startTemporaryForRunning`), so they don't depend on Android's SOCKS client consulting a global Authenticator. Tests: `V2RayLocalSocksAuthTest`.
- Ghost mode: `readDiscussion` (forum topics, channel comments) and `readSavedHistory` (channel direct messages) are now read receipts (`AyuGhostUtils.isReadReceipt`). "Go offline after online" also follows reactions, forwards and inline results (`isOnlineAction`). "Seen on interaction" reads only the topic (`readDiscussion`) and uses a permit bound to its own request (`allowOnce`), so another chat's receipt can't take it; reactions in forums don't mark the whole forum. New "Warn before story" (`StoryViewWarning`), hidden-for-this-viewer option reuses the story read filter; the hidden NaConfig `disableSendReadStories` is migrated into `sendReadStoryPackets`. Tests: `GhostRequestFilterTest`.
- File transfers and file size limits use the real Premium flag (`UserConfig.isRealPremium`), matching tgnet's native budget; on-device transcription defaults follow the real flag too.
- Proxy health: jitter EWMA in the score; `ProxyQualityStore` keeps health per network (Wi-Fi / mobile operator MCC+MNC) and per proxy (hashed dedup key), bounded to 400 entries, across restarts and subscription refreshes. Tests: `ProxyQualityStoreTest`.
- Hysteria2 links (`hysteria2://`, `hy2://`) map to Xray-core's `hysteria` outbound (version 2, TLS h3); port hopping, salamander obfs and insecure-without-pin are refused (Xray removed allowInsecure). Tests: `V2RayHysteria2Test`. A real Hysteria2 server connection was not tested.
- Subscription job requires battery-not-low (API 26+).

Not done in this round (report priorities 2/3/5/6/8): in-app speed benchmark, adaptive transfer budget, degradation-triggered switching, single-core batch probing, DNS/IP cache, anti-DPI fragment options, calls through the proxy. They need device measurements first.

Widget engine crash (found by the emulator smoke test on the 13.3.1 build): 13.3.1 preloads the widget engine in an app zygote (`WidgetEnginePreload`), where there is no application context. Parvagram's `BuildVars` static block reads `ApplicationLoader.applicationContext`, and the 13.2.2 sync had replaced upstream's `BuildConfig.DEBUG_PRIVATE_VERSION` with `BuildVars.DEBUG_PRIVATE_VERSION` in the twidget package, so the widget process died with `ExceptionInInitializerError` (this is most likely also the "widget process dies after ~1 s" seen after the 13.2.2 sync). Fix: a real `BuildConfig.DEBUG_PRIVATE_VERSION` field (false), upstream's `BuildConfig` references restored in the twidget package, and `BuildVars` tolerates a missing context. The unit test failure seen on the way (ManualProxyChecksTest, UnsatisfiedLinkError) came from a NaConfig migration placed in NekoConfig's load path; it now runs at runtime (`NekoConfig.migrateStoryReadSwitch`).

## Send failure (red "!") and privacy rows after 13.3.1 — investigation, December 2026

User report: after installing 13.3.1, messages and video messages fail (red "!") and privacy rows don't open. Both accounts failed at first; later one recovered and the other did not. The user connects through a VPN, not the app's proxy. Another client on the same connection sends fine.

### Checked between the last good release (`3636b87ac`, 13.2.2) and 13.3.1 (`21cba7f58`)

| Area | Finding |
|---|---|
| Send and privacy code (`SendMessagesHelper`, `ContactsController`, `PrivacySettingsActivity`) | Unchanged. |
| TL schema (`TLRPC`, `tl/*`) | Identical to upstream 13.3.1, except Nagram's own non-wire helpers. |
| Native tgnet | No change between the two releases. |
| Captcha and Play Integrity paths | Unchanged. |
| Ghost filter | Drops only read receipts and story views, never sends. |
| V2Ray SOCKS credentials | Used only when a V2Ray proxy is active. |
| DB 181→182 | Only creates `onchain_offer_intents`. |

**No client-side regression was found.**

### CI cannot test login, send or privacy right now

The Telegram test DC accepts `auth.sendCode` (`SentCodeTypeSms`, length 5) but rejects the documented code (the DC digit repeated) with `PHONE_CODE_INVALID`. This held for:
- the app;
- Telethon with api_id 4 and with the Telegram X api_id;
- DC 1, 2 and 3;
- code lengths 5 and 6.

Why the server refuses is not known. The UI test now reports these checks as "could not be tested". They still block publishing. Until then, send and privacy are **device-only**, not CI-verified.

### Diagnostics added

When a server response can't be parsed, upstream drops the callback, so the request stays pending forever. That path now:
- logs `ParvaRpc <Method> response parse failed`;
- shows `RESPONSE_PARSE_FAILED` with *Toast all RPC errors* on.

Server errors were already logged as `ParvaRpc <Method> <code> <text>`.

Root cause is open, pending device evidence:
- the RPC error text from the failing account;
- whether 13.2.2 or the official app sends on that account at the same moment.

### Root cause found: CONNECTION_LAYER_INVALID

With *Toast all RPC errors* on, the failing account showed `help.getAppConfig: CONNECTION_LAYER_INVALID`.

- 13.3.1 declares layer 234 (same as upstream). Release builds use Parvagram's own api_id (11535358).
- The server did not yet accept layer 234 from that api_id, apparently per DC, so one account recovered earlier. That part is an inference.
- The previous release declared layer 233 and worked.

### Fix: adaptive layer (`org.telegram.tgnet.LayerPolicy`)

- **Fallback:** when any request fails with `CONNECTION_LAYER_INVALID`:
  - the client switches every account to layer 233 at runtime (`native_setLayer`, which resets each DC's init version so `initConnection` is sent again);
  - it re-sends the failed request, at most 200 per process;
  - it stays on 233 for 3 days, then tries 234 again.
- **Persistence:** the fallback is stored per newest layer, so the next sync starts on its own new layer.
- **Reading layer-233 responses:**
  - New `_layer233` classes cover `updates.difference`, `updates.differenceSlice`, `messages.dialogs`, `messages.dialogsSlice` and `messages.peerDialogs`. These types gained a leading `flags`/`topics` in 234.
  - The old constructor IDs are accepted for `updates.channelDifference`, `updates.channelDifferenceTooLong`, `messages.forumTopics` and `updateChannelTooLong`. Their 234 additions are behind flags that a 233 server never sets.
  - Request constructors that changed are sent in their 234 form; the server parses method constructors independently of the declared layer. This is an assumption to confirm on a device.
- **Tests:** `LayerFallbackTest` covers the policy (persistence, no loop when 233 is rejected too) and parses every changed 233 layout. It also checks that the 234 layout still parses.
- **UI test gate:**
  - When the only critical failures are "COULD NOT BE TESTED", the run exits 3. A pre-release may then go out for a device test.
  - Stable promotion stays manual.
  - Crashes and real failures still exit 2 and block.
- **Device-only:** the actual fallback against the production server.

Follow-up from review:

- **Layer stays declared across restarts.** tgnet re-sends `initConnection` only on an app version change. So when an account's layer differs from the one it last declared (stored per account), it is declared again right after native init. This is what makes the 3-day retry of 234 actually reach the server. `setLayer` now always resets the init versions.
- **Resent requests don't repeat side effects.**
  - They use the caller's unwrapped callback, so ghost hooks don't run twice.
  - Upload parts and secret-chat sends are not resent, because their payload is freed after serialization. Their own retry paths handle them.
- **The UI-test "untestable" result is narrower.** It applies only when the peer login failed with `PhoneCodeInvalidError`. A crash or network loss stays a failure.
- **Device checklist:**
  - A `CONNECTION_LAYER_INVALID` toast may appear once (with *Toast all RPC errors* on); after that, sends work.
  - Old red "!" messages need a manual resend.
  - On both accounts, check that:
    - the chat list loads;
    - pinned chats show;
    - messages received while offline arrive;
    - privacy rows open;
    - forum topic lists load. `getForumTopics` is sent in its 234 form.

### User reports after 13.3.1, December 2026

- **Long video messages stopped at 1 minute.** Upstream's new recorder (`InstantCameraView2` → `RoundVideoSession`) has its own 60 s default. It now gets `RoundVideoLimit.maxMs()`.
- **Hidden GIFs page showed broken tiles.**
  - Tiles now prefer the copy in the saved-GIFs list, which has current file references.
  - Hidden saved GIFs without a stored copy now show too.
  - Images use the `"gif<id>"` parent, so `FileRefController` can renew an expired reference.
- **Language tools removed at the user's request.** No code paths were deleted; only the entry points are hidden.

  | Removed | How |
  |---|---|
  | Translate and OpenCC entries in the input ⋮ menu | Hidden |
  | Pangu settings section and the "send with/without Pangu" option | Hidden |
  | Message-menu translate toggle | Hidden |
  | Pangu, full-width conversion and message translate, if previously on | `LanguageToolsOff` switches them off at startup |

- **Device-only:** recording past 1 minute, and the hidden GIF tiles.


## User requests, December 2026 (second round)

### Input field and the scheduled button
- Cause: when a message is scheduled the calendar button appears while text is in the field, but
  `updateScheduleButton` never laid the field out again (its `updateFieldRight` call was commented out
  upstream), so the text ran under the button. Fixed: it now calls `updateFieldRight(lastAttachVisible)`.
- The typing ⋮ menu on the attach button (replace text, link preview, sign) is off by default (new key
  `ParvaTypingMenu`, the old value is not migrated) and is a toggle in Parvagram › Chats; the duplicate
  row in Nagram's chat settings is gone. "Replace text" finds a word in the typed text and replaces it.
- Device only: schedule a message with text in the field, in both menu modes.

### Translation (English to Persian)
- Reuses Nagram's `Translator` (Google `translate_a/single`, no key; Microsoft Edge as the other free
  provider) and the inline message translation (`MessageTrans.kt`). The message menu offers
  "Translate" only when at least 30% of the letters are in another script than the target language
  (`ParvaTranslate.shouldOffer`); polls and translated messages keep it. The selection toolbar item
  follows the same on/off setting.
- `ParvaStartupMigrations` (was `LanguageToolsOff`) switches translation back on once and sets an
  unset target to Persian; Pangu and full-width conversion stay off; the local Premium value is deleted.
- Privacy: the network log no longer stores queries, request headers/bodies, error messages quoting a URL
  or (except plain GETs that aren't translations) responses, and the ktor logger no longer prints to logcat
  (`NetworkLogRedaction`). Before, every translated text was kept in the log database.
- Translation requests go directly, not through the Telegram proxy. The sandbox could not reach
  translate.google.com, so the endpoint is unverified here (device check needed).

### Local Premium removed
- Config, rows (Ghost page and Experimental), the `isPremium`/`premiumLocked` overrides, the diagnostic
  line and strings (all locales). `isRealPremium` callers use `isPremium` again, which is real Premium.

### Bubble corners
- Checked: the radius is consistent (`SharedConfig.bubbleRadius`, max 17, fits the 50x40dp cached
  nine-patch; grouped sides use 6dp on purpose). The circular arcs meet the edges with a curvature jump.
- New: smooth corners (`SmoothCorner`, Figma-style smoothing 0.6) for text bubbles: same visible radius,
  each corner eases into the edges; less smoothing when the bubble is too short. Media bubbles keep
  circular corners (the photo inside is clipped with circular corners). Toggle "Smooth bubble corners"
  (on by default) in Parvagram › Chats › Appearance.
- Solid-colour bubbles are drawn from a cached nine-patch, and a nine-patch drawn smaller than its fixed
  corners squashes them. So there are two caches: a big one (about 74x62dp) holding whole smooth corners,
  used only for bubbles at least that big, and the stock 50x40dp one for shorter bubbles, rendered with
  circular corners (a smooth corner would cross its stretch lines). Shadow and transition images stay
  stock and circular (the difference to a smooth edge is under 0.3dp). The cached image's alpha is set at
  draw time, since `setAlpha` reaches only the cache of the current size.
- Net effect: one-line bubbles keep circular corners, taller ones get smooth corners. Device check needed.

### Experimental moved to Parvagram › Advanced (tabs)
Same cells and handlers, shown in four tabs (Appearance, Chats & media, Privacy & filters, Network &
storage) that switch by tapping or swiping; on the first tab a right swipe goes back. Settings search
and setting links switch to the right tab. Nagram's "hidden features" gate is gone. Reviewed in code
(not on a device):

| Option | Result |
| --- | --- |
| Proxy auto switch | removed: nothing reads it (ProxyRotationController does the switching) |
| Hide sponsored messages | removed here: same option in Ghost settings |
| Ghost mode link | removed here: Ghost settings is its own Parvagram row |
| Don't send story read | removed here: migrated into Ghost settings at start, then unused |
| Local Premium | removed (see above) |
| All other rows | kept; each config has a reader in the app (checked with grep incl. `src/main/kotlin`) |

## User requests, December 2026 (third round) — version 1260

- **Advanced tabs**: each tab has an icon (palette, chats, lock, globe) tinted like its text, and the strip has room at both ends (48dp tall, hairline under it). The list sat under the strip because `BlurredRecyclerView` resets its own top margin to pull the list under the action bar; the room is now list padding (`topPadding`), so the first section starts below the tabs.
- **Speed option (`enhancedFileLoader`)**: reviewed in code and kept, because it does something real. Downloads use Telegram's own "experimental" parameters: 512 KB parts with 8 requests at a time, instead of 128 KB and 4. Uploads of files up to 10 MB use 512 KB parts; the bytes in flight stay the same. It now turns itself off on 2G-class connections (`ApplicationLoader.isConnectionSlow`), and the row explains exactly this. No speed figures are claimed (none measured).
- **Speech to text, model download**:
  - The ring in the Download pill now has a stop mark. Tapping it stops the model's download through `FileLoader.cancelLoadFile`; the part already downloaded stays in the cache, so a new Download resumes from there.
  - A download still queued behind another model stops at once.
  - The row shows "12.4 MB of 34 MB" and a progress bar under the name (row height unchanged).
  - The whole section is translated into Persian.
- **Bubble corner preview, likely cause**: `MessageDrawable.PathDrawParams` cached the bubble path by bounds only. A new radius, or smooth corners turned on or off, kept the old corners on bubbles drawn by path (gradient or selected). The radius and smooth flag are now part of the cache key. Plain-colour bubbles use the nine-patch, which was already keyed by radius, so with a plain theme the cause may lie elsewhere. Device-only.
- **Deleted messages, media**:
  - Telegram stops serving a file once its message is deleted: refreshing the file reference asks for the message, which is gone. The client does not block it.
  - So, in private non-bot chats whose deleted messages and media are kept, the stock auto-download now also takes music, voice and round video messages (`DeletedMediaPrefetch`, unit tested):
    - music up to 20 MB on Wi-Fi and 8 MB otherwise; voice and round video up to 32 MB;
    - only on a network whose auto-download preset is on;
    - through the same decision that drives the receipt-time download (`MessagesStorage`, messages under 15 minutes old) and the in-chat one.
    
    Groups and channels follow the user's own auto-download settings.
  - A kept deleted message whose cache file was cleared plays from its copy in Saved Attachments (`MessageObject.checkMediaExistance`, `MessageHistoryController.keptMediaPath`).
  - Media that was never on the device before deletion still cannot be recovered.
- **Activity list (chat menu, user chats)**: `ContactChangesActivity.forUser` shows one contact in four swipeable tabs:
  - **All**;
  - **Profile**: photo, name, username, bio;
  - **Online**: online and offline;
  - **Other**: phone, block.
  
  Online/offline history is new and starts with this version. An earlier history store was removed by a migration, so nothing older exists. It holds only what Telegram pushes while the app is connected: `ActivityHistory` keeps one file per account and user, bounded to 300 entries. It stores only the `updateUserStatus` online/offline statuses Telegram sends, with the device's receive time and Telegram's own time. Hidden statuses are never written. Recording follows the local last seen setting and is deleted with the account. Each empty tab says why it is empty (tracking off, contact not selected, or nothing received yet).
- **Tests**:
  - `ActivityHistoryTest` (5) and `DeletedMediaPrefetchTest` (2) ran locally with JUnit against the real classes (a stub supplied the `ContactChanges` constants), and all 7 passed. Both are in the CI `--tests` list.
  - Device-only: tab look, stop/progress, corner preview, music prefetch and kept-copy playback, and the activity list with a second account.

## Bot menu button in RTL — version 1261

- Problem (user screenshot, Persian UI, bot with a mini app): the blue menu button next to the input stretched with only its icon inside, and its title ("فروشگاه") was drawn over the input's icons and hint.
- Cause: `BotCommandsMenuView` built the title's `StaticLayout` 60% of the screen wide with `ALIGN_NORMAL`. An RTL title is aligned to that layout's right end, so it landed far outside the button. The button itself was measured with the text's real width, which is why it stretched empty.
- Fix: the layout is now as wide as the title (capped at 60%, ellipsized beyond), and the title is drawn from its line's own left edge. It now sits right after the icon in both directions.
- The input's margins (emoji button, field) already follow the button's measured width, unchanged. The click (open the mini app or the commands) is unchanged.
- Test: `BotMenuTitleWidthTest` (Robolectric, in the CI list).
- Device-only: how it looks with a Persian bot title, collapse and expand while typing, and opening the mini app.

## Round video: stop that didn't stay stopped, playback stuck after a full download — version 1262

- **Stop restarted the download**:
  - Cause 1: re-binding the bubble (any update of the chat) went through `ChatMessageCell.setMessageContent`, whose round/GIF auto-download check ignored `loadingCancelled`, so the video was requested again. The button paths already honoured the flag.
  - Cause 2: the stop button only cancelled the bubble's own image request. A copy of the file queued by auto-download (`DownloadController`, which never retries a cancel) kept coming down.
  - Fix: the flag is honoured on re-bind, the stop also cancels the file in `FileLoader`, and `ChatActivity.replaceMessageObjects` carries the flag to the new object when an update replaces the message.
- **Playback stuck though fully downloaded**:
  - Likely cause: a round video that started playing from the stream (`tg://`, before its file was all there) can stay buffering on that stream after the download completes. On a stream error, `MediaController` only logged it and stayed stuck.
  - Fix: buffering for 3 s while playing, or a player error, when the file is now whole on the device restarts playback from the file at the same position, once per playback (`RoundPlaybackRecovery`). Partial files and playback already from the file are left alone.
- **Tests**: `RoundPlaybackRecoveryTest` (2) ran locally and passed; it is in the CI list.
- **Device-only**: stop staying stopped while the chat updates, and recovery from a real stall.
