# FOOTPRINT

FOOTPRINT is a user-controlled register of public URLs that the user wants to review.

## First version

- Manually record a platform, content type, public HTTPS URL, status and optional note.
- Encrypt each record locally with AES-GCM using a key held by Android Keystore.
- Store records in the app's private no-backup directory.
- Allow the user to delete a local record.

## Privacy boundaries

FOOTPRINT does not read browser history, inspect other apps, crawl profiles, scrape platforms, or send requests to third parties. No background collection is performed.

A local record is only a reminder and tracking aid. Deleting it does not remove the remote content. A status such as "Suppression confirmée" is user-entered and is not independently verified by the app.

## Follow-up work

- Add edit/update support for existing records.
- Add export under explicit user action, with a clear warning about plaintext exports.
- Add platform-specific deletion guidance and request templates without automating account access.
- Add unit/instrumentation tests for encryption, corruption handling and deletion.
