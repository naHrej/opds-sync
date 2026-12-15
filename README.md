# OPDS Sync

A minimal, e-ink friendly Android OPDS 1.2 client designed for Boox and other Android e-readers. Browse your self-hosted OPDS catalog (such as Grimmory, Calibre-Web, or Kavita) and manually download the books you want to a local folder.

## Features

- **OPDS 1.2 Catalog Browsing:** Navigate shelves/categories with Previous/Next pagination.
- **Search & Filter:** Filter the current list by title or author, or query the server directly when OpenSearch is advertised.
- **Single-Tap & Batch Downloads:** Tap any book format button to download, or toggle **Select Multiple** mode to batch-download selected books.
- **Author Subfolders:** Saves books to `<Author>/<Title>.<ext>` inside your chosen folder (using Android's Storage Access Framework).
- **Ebooks Only Mode:** Optional setting to hide audiobooks (`audio/*` and common audio formats).
- **Optional Auth & Local HTTPS:** Supports HTTP Basic Auth and an optional **Trust self-signed HTTPS** toggle for local network servers.
- **E-Ink Friendly UI:** High-contrast black-on-white Compose UI with no animations.

## Setup

1. Install the APK from [Releases](../../releases).
2. Open **Settings** and enter your OPDS feed URL (e.g., `http://192.168.1.100:8080/opds`).
3. Optionally enter a username/password, enable **Trust self-signed HTTPS**, or enable **Ebooks only**.
4. Tap **Choose Folder** to select your local books directory.

## Building from Source

```bash
./gradlew assembleDebug
```
