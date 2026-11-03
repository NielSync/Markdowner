# Markdowner

Convert any web page into clean Markdown on your Android device — clip articles,
save them as `.md` files, and share them anywhere.

**Markdowner is a from-scratch Kotlin rebuild of [markdownr](https://github.com/sanzoghenzo/markdownr)**
by [@sanzoghenzo](https://github.com/sanzoghenzo). It keeps the original's core
idea — grab a URL, turn it into Markdown, share it — and its converter output
format, but replaces the Flutter stack with a fully native Android
implementation. The result is an app that is an order of magnitude smaller,
starts faster, and never blocks its UI on heavy parsing.

## Features

### Conversion
- **URL to Markdown** — paste a link (or share one to Markdowner from any app)
  and get clean Markdown: ATX headings, fenced code blocks with language tags
  preserved, `-` bullet lists, tables of links and images.
- **Readable extraction** — boilerplate, ads, and navigation are stripped using
  [Readability4J](https://github.com/dankito/Readability4J), the same engine the
  original app wraps — but in-process instead of through a bridge.
- **Automatic charset detection** — non-UTF-8 pages (GBK, Shift-JIS, ISO-8859…)
  are decoded correctly.
- **Consistent output** — every document gets a single `# Page Title` heading
  followed by a plain-text `Source: <url>` line; headings in the page body that
  duplicate the title are removed automatically (code blocks are never touched).
- **Always responsive** — fetching, parsing, and conversion all run on background
  dispatchers. The UI thread never blocks.

### Preview
- **Live Markdown rendering** with [Markwon](https://github.com/noties/Markwon) —
  headings, lists, emphasis, links, code, and **remote images**, loaded
  asynchronously.
- Toggle between the raw Markdown text and the rendered preview.

### Saving and sharing
- **Save as `.md`** — writes the converted document straight into your
  **Downloads** folder (no permissions needed on Android 9+), with a toast
  telling you exactly where it landed. Filenames are derived from the page
  title and never overwrite existing files.
- **Share** — standard Android share sheet, so you can send the Markdown to any
  app; the page title travels as the subject, and your target app's own title
  handling is respected.
- **Share-to-convert** — share a URL from your browser into Markdowner and it
  pre-fills and converts it immediately. No share sheet opens automatically.

### Recent conversions
- The **10 most recent conversions** are kept and shown right below the URL bar
  whenever the screen is idle — tap one to re-convert it, or clear the list with
  one tap.

### Options (all persisted)
- Include YAML **front matter** (`created`, `source`, `author`)
- **Include images** in the converted page
- Include the article **excerpt** as a blockquote
- Toggle the **body** on/off (front matter / metadata only)
- Show the rendered **preview** or the raw text

### Design
- **Material You / Monet** — colors follow your wallpaper automatically via
  dynamic color; light and dark themes both fully supported, and switching your
  system theme updates the app instantly.
- Edge-to-edge layout with transparent status and navigation bars.
- Themed splash screen featuring the app icon on your wallpaper-derived
  background; adaptive launcher icon with a **monochrome layer** for Android 13+
  themed icons.

### Small by design
- **~2.1 MB** release APK — no Flutter engine, no WebView, no bundlers; just
  Kotlin, Material Components, OkHttp, Jsoup, Readability4J, CopyDown, and
  Markwon, R8-minified with resource shrinking.
- Release-only builds: every APK is R8-minified and installable, and each build
  is uniquely stamped (`versionCode` increases with every build, `versionName`
  carries the build timestamp) so installs are always trackable and upgradable.
- Privacy-first: no analytics, no tracking, no accounts. The only permission on
  modern Android is network access.

## Building

Requirements: JDK 17 and Android SDK (platform 35).

```bash
./gradlew assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Every push to this
repository triggers a GitHub Actions workflow that builds the release APK and
publishes it as a downloadable artifact — check the **Actions** tab.

## Acknowledgments

- [markdownr](https://github.com/sanzoghenzo/markdownr) — the original Flutter
  app by [@sanzoghenzo](https://github.com/sanzoghenzo). Markdowner replicates
  its converter output format (title heading, `Source:` line, front matter, and
  the share-subject behavior) as a native rebuild.
- [Readability4J](https://github.com/dankito/Readability4J),
  [CopyDown](https://github.com/furstenheim/copy_down) (turndown port),
  [Jsoup](https://jsoup.org/), [OkHttp](https://square.github.io/okhttp/),
  [Markwon](https://github.com/noties/Markwon).
