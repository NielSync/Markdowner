# 📄 Markdowner

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Made%20with-Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin">
  <img src="https://img.shields.io/badge/Material%20You-dynamic%20theming-6750A4" alt="Material You">
  <img src="https://img.shields.io/badge/APK%20size-%7E2%20MB-34A853" alt="APK size">
</p>

**Markdowner** turns any web page into clean, readable **Markdown** — right on your phone. 📰 ➡️ 📝

Share a link from your browser, tap **Convert**, and get a distraction-free article you can save as a `.md` file or send to any app. No ads, no accounts, no tracking — and the whole app is smaller than two photos.

> 💡 Markdowner is a native Kotlin rebuild of the open-source app [markdownr](https://github.com/sanzoghenzo/markdownr) — same great conversion format, rebuilt to be faster and ~10× smaller.

## ✨ Features

### 🔄 One-tap conversion
- Paste a URL — or share one from any app — and Markdowner fetches the page and converts it into clean Markdown.
- Articles come out tidy: ads, menus, and clutter are stripped; headings, lists, links, and code blocks are preserved.
- Code snippets keep their language tags (```python, ```js, …).
- Non-English pages work too — character encodings are detected automatically.

### 🤖 AI summaries
- Configure a **Gemini** or **OpenAI-compatible** API key in Settings, then summarize any converted page into a concise Markdown digest — a short overview plus the key bullet points.
- The summary appears above the original content, so your saved and shared `.md` files carry it too.

### 👁️ Beautiful preview
- See the rendered result before you save or share — **including images from the page**.
- Or flip to the raw Markdown text with a single toggle.

### 💾 Save & share
- Save any conversion as a `.md` file straight into your **Downloads** folder — a toast tells you exactly where it landed.
- Share to any app — notes, editors, messaging — with the page title as the subject.

### 🕘 Recent conversions
- Your last 10 pages stay one tap away, so re-converting a favorite page takes seconds.

### 🎛️ Simple options
- Include YAML **front matter** (`created`, `source`, `author`), the article **excerpt**, or **images**.
- Toggle the body or the preview on and off — everything is remembered between launches.

### 🎨 Material You
- Colors follow your wallpaper automatically, in both light and dark mode.
- Themed app icon, themed splash screen, and an edge-to-edge design.

### 🔒 Private by design
- No ads, no analytics, no accounts, no tracking. One permission: internet.

## 📥 Installing

1. Open the **[Actions](https://github.com/NielSync/Markdowner/actions)** tab and pick the newest **Build APK** run.
2. Download the **`app-release`** artifact and install it on any Android 8.0+ device. That's it!

Developers can also build it themselves:

```bash
./gradlew assembleRelease
```

## 🧰 Under the hood

| | |
|---|---|
| Language | Kotlin |
| UI toolkit | Material Components (Material 3) |
| HTTP | OkHttp |
| HTML parsing | Jsoup |
| Article extraction | Readability4J |
| HTML → Markdown | CopyDown |
| Markdown rendering | Markwon |

## 🙌 Acknowledgments

Markdowner is a **Kotlin rebuild of [markdownr](https://github.com/sanzoghenzo/markdownr)** by [@sanzoghenzo](https://github.com/sanzoghenzo) — thank you for the original idea and the conversion format this app follows.
