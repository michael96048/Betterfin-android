# Privacy Policy

Betterfin is an Android phone and tablet client that you point at a Jellyfin server you choose.

## What Betterfin does not do

- Betterfin does not include telemetry, analytics, advertising, or third-party tracking.
- Betterfin does not operate a cloud account, proxy, or hosted Jellyfin server.
- Betterfin otherwise talks only to the Jellyfin server you configure.

## What Betterfin does communicate

Betterfin communicates with:

1. The Jellyfin server URL that you enter or select on your phone or tablet.
2. Standard Android platform services required to run an app. Betterfin does not add extra tracking on top of those platform services.
3. The Betterfin API, a Cloudflare Worker, when you submit feedback, when automatic error reports are enabled, or when the app checks a free-trial or unlock-code status.

Login credentials and session tokens are stored on the device so the app can reconnect to **your** server. That data is sent only to the Jellyfin server you configured.

Show-shuffle playlist membership is stored on your Jellyfin server as user display preferences for the Betterfin client, with a local copy on the device as a fallback.

Show-Shuffle recently-played episode timestamps and the previous watch-state snapshot are stored locally on the device. While a Show-Shuffle session is playing, Betterfin keeps those episodes out of Continue Watching and Next Up. A finished shuffled episode is marked played on your Jellyfin server. An unfinished shuffled episode keeps the watched state, play count, last played date, and resume position it had before shuffle playback.

A Movies and TV Shows title cache is stored on the device so search can show local matches quickly. The cache contains item ids, titles, years, and image tags from the Jellyfin server you configured. It is not sent to the Betterfin API. You can clear and rebuild it from Customize Home rows.

Watch Later uses a Jellyfin playlist on the server you configured.

Who's watching profiles and optional 4-digit PINs are stored only on this device.

## Optional feedback

If you use **Report a Problem / Suggest a Feature**, Betterfin sends the message you type, the report type, the platform name `android`, and the app version `0.9.32` to the Betterfin API. You may opt in to attach safe non-personal diagnostics: OS version, device model, and an error code. Server addresses, usernames, passwords or tokens, IP addresses, and watch history are not included.

## Automatic error reports

**Auto-Send Error Reports** is on by default during the beta. You can turn it off in Betterfin Settings, on the same page as **Feedback & Crash Reports**.

When enabled, Betterfin sends a sanitized error summary and stack trace to the Betterfin API (a Cloudflare Worker), with `type: "bug"`, `platform: "android"`, and `app_version`. Reports are sanitized so they do not include server addresses, usernames, passwords or tokens, IP addresses, or watch history. Repeated identical errors are throttled.

## Trial and unlock codes

Betterfin can check a 7-day free trial and redeem a single-use unlock code through the Betterfin API. Those requests send a one-way anonymous device hash, the platform name, and the app version or unlock code. The hash is derived from an Android identifier and is not a raw device ID. Betterfin does not send a Jellyfin server URL or username with those requests.

## Your Jellyfin server

Your Jellyfin server administrator controls how that server stores accounts, library metadata, and playback activity. Review the privacy practices of the server you connect to.

## Contact

Privacy questions about Betterfin should be filed against this repository. Do not include server URLs, passwords, or other personal data in public issues.
