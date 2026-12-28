# Privacy Policy

Betterfin is an Android phone and tablet client that you point at a Jellyfin server you choose.

## What Betterfin does not do

- Betterfin does not include telemetry, analytics, advertising, or third-party tracking.
- Betterfin does not send your library, playback history, credentials, or Jellyfin server URL to the Betterfin developers unless you choose to submit feedback.
- Betterfin does not operate a cloud account, proxy, or hosted Jellyfin server.

## What Betterfin does communicate

Betterfin communicates with:

1. The Jellyfin server URL that you enter or select on your phone or tablet.
2. Standard Android platform services required to run an app. Betterfin does not add extra tracking on top of those platform services.
3. The Betterfin service, only when the app checks a free-trial or unlock-code status, or when you submit optional feedback.

Login credentials and session tokens are stored on the device so the app can reconnect to **your** server. That data is sent only to the Jellyfin server you configured.

Show-shuffle playlist membership is stored on your Jellyfin server as user display preferences for the Betterfin client, with a local copy on the device as a fallback.

Show-Shuffle recently-played episode timestamps are stored locally on the device. Show-Shuffle playback does not update Jellyfin watched status, resume position, Continue Watching, or Next Up.

Who's watching profiles and optional 4-digit PINs are stored only on this device.

## Optional feedback

If you use **Report a Problem / Suggest a Feature**, Betterfin sends only the message you type, the report type, the platform name `android`, and the app version `0.1.0-beta.13`. You may opt in to attach safe non-personal diagnostics: OS version, device model, and an error code. No personal information, server details, or watch history will ever be transmitted.

**Auto-Send Error Reports** is on by default and can be turned off in Settings. When enabled, Betterfin sends a sanitized error summary and stack trace with `type: "bug"`, `platform: "android"`, and `app_version`. Server URLs, tokens, usernames, and watch history are stripped before sending. Repeated identical errors are throttled.

## Trial and unlock codes

Betterfin can check a 7-day free trial and redeem a single-use unlock code. Those requests send a one-way anonymous device hash, the platform name, and the app version or unlock code. The hash is derived from an Android identifier and is not a raw device ID. Betterfin does not send a Jellyfin server URL or username with those requests.

## Your Jellyfin server

Your Jellyfin server administrator controls how that server stores accounts, library metadata, and playback activity. Review the privacy practices of the server you connect to.

## Contact

Privacy questions about Betterfin should be filed against this repository. Do not include server URLs, passwords, or other personal data in public issues.
