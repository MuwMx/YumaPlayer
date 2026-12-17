# Pull Request

## Summary

<!-- Describe the change in 2-5 concise sentences. -->

## Cause

<!-- For bug fixes: explain the verified root cause. For features/refactors, write "N/A". -->

## Linked Work

- Closes:
- Related:

## Change Type

- [ ] Feature
- [ ] Bug fix
- [ ] UI / UX
- [ ] Performance / memory
- [ ] Playback / Media3
- [ ] Lyrics / provider integration
- [ ] Data / Room / Network
- [ ] Build / CI / Dependencies
- [ ] Localization / Docs

## Affected Modules

- [ ] `:app`
- [ ] `:core` / `:core:innertube`
- [ ] `:core:audio-dsp`
- [ ] `:designsystem`
- [ ] `:database`
- [ ] `:lyrics:*`
- [ ] Other:

## Tested on

<!-- Device model(s), Android version(s), and specifically note API < 31 if applicable. -->

- Device / Emulator:
- Android version (note API < 31 if tested):
- Build variant:

## Not covered

<!-- Explicitly list what was not tested, out-of-scope behavior, or known limitations. -->

## Screenshots / Recordings

<!-- Required for UI, player, lyrics, widget, and visual changes. -->

| Before | After |
| --- | --- |
|  |  |

## Checklist

- [ ] Affected modules compile and tests pass without new compiler warnings.
- [ ] Clean Architecture & module boundaries respected (`UI -> ViewModel -> UseCase -> Repository`, `collectAsStateWithLifecycle()`, no `runBlocking`).
- [ ] No unsolicited changes, hardcoded secrets, or sensitive data in logs/commits.
- [ ] User-facing strings use `stringResource()` and Compose touch targets/insets are preserved (if UI changed).
