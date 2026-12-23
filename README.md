# FlipMe — Flashcard SRS (Android & Web/iOS PWA)

> **[English](#english)** | **[Tiếng Việt](#tiếng-việt)** | **[Changelog](CHANGELOG.md)** | **[Web / iOS PWA](https://hailmit.github.io/flipme/)**

A lightweight, offline-first flashcard app for **Android** (Kotlin + Jetpack Compose + Material 3) and **iOS / Web / Desktop** (zero-build PWA on GitHub Pages), powered by **FSRS-5**, **3D card flip animations**, **Cloze Deletion**, **Anki `.apkg` & grouped `.zip` / `.csv` / `.txt` import**, **Forest-style Statistics**, **GitHub Offline Deck Library**, and **In-App Updates via GitHub Releases**.

---

## English

### Key Features (`v0.7.4`)
* **FSRS-5 Spaced Repetition:** Pure-Kotlin (Android) and Pure-JS (PWA) FSRS-5 scheduler with live interval previews (`Again / Hard / Good / Easy`), intraday learning steps, auto-unbury on new day, configurable daily caps, and desired retention.
* **Smart Weighted Quick Quiz (A/B/C/D):** Launch a 4-choice quiz (up to 20 cards) from any deck's `⋮` menu — automatically prioritizes struggling/new/due cards and reduces mature (`≥ 21d`) card frequency, with instant Green/Red feedback and one-tap **Retry Wrong Questions** at the end without modifying FSRS-5 scheduling.
* **Built-in Text-to-Speech (TTS):** One-tap speaker button (`🔊`) in both Reviewer and Quiz screens — 100% offline with automatic language detection (**English / Vietnamese / Japanese**) and natural voice selection.
* **Daily Goal Slider:** Set an achievable daily target (`5–100` cards/day in steps of 5, with quick `10 / 20 / 30 / 50` presets) and track unique cards studied today with a live progress banner.
* **3D Flip Animation & Desktop Shortcuts:** Smooth 3D card flip (`rotationY` with perspective) — tap anywhere on the card to flip back and forth, with session progress bar, Undo, Flags, Bury, and Suspend. On Desktop Web, press `Space` to flip, `1–4` to rate, and `Ctrl+Z` to undo.
* **3 Note Types + Image Support:**
  * *Basic* & *Basic (Reversed)*
  * *Cloze Deletion* (`{{c1::answer}}` and `{{c1::answer::hint}}`) with one-tap `[...]` Cloze button in the editor.
  * Attach local images on **both Android & Web/iOS PWA** (auto-compressed to offline WebP/JPEG) or online image URLs.
* **Grouped Decks & Flexible Import/Export:**
  * **Grouped `.zip` Packs & Accordion UI:** Drop a `.zip` containing multiple `.csv`/`.txt` files to automatically build a collapsible **Parent Deck → Subdecks** tree (`▸ / ▾`) with highlighted expanded parents and auto-collapsing siblings.
  * **Anki `.apkg`:** Direct client-side import on **both Android & Web/iOS PWA** (extracts notes, Cloze cards, and embedded images offline).
  * **`.csv` / `.tsv` / `.txt`:** Auto-detects `,`, `;`, or Tab; supports UTF-8 BOM, Anki `#separator:` directives, optional `Deck` (`Parent::Child`) column, and 1-column Cloze lines.
  * **Cross-Platform Full Backup/Restore (`.json`):** Export and restore complete `.json` backups (decks, notes, FSRS-5 schedules, and review logs/streaks) seamlessly between **Android ↔ iOS/Web PWA**, plus per-deck `.csv` export.
* **GitHub Offline Deck Library (Auto-Categorized):**
  * Pre-configured for `Hailmit/flipme` (editable for any public/private repo).
  * Recursively scans `decks/**` (`.csv`, `.tsv`, `.txt`, `.apkg`, `.zip`) and **automatically creates Category Filter Chips** from subfolders (e.g. `decks/Ngoai-ngu/`, `decks/Vo-thuat/`, `decks/Y-khoa/`) with search and persistent **`✓ Downloaded`** badges.
* **Forest-Style Statistics (`7d | 1m | 1y`):**
  * Switch between **7 days**, **1 month** (with 30-day **Heatmap**), and **12 months**.
  * Tracks total reviews, focus time, **Streak**, **Retention %**, **Topic/Deck Distribution**, and card maturity breakdown.
* **Topic-Grouped Card Browser:** Filter by deck/topic or status (`New / Learning / Due / Suspended`) with grouped topic headers.
* **Smart Daily Study Reminder (Android):** Configurable daily reminder with Material 3 `TimePicker` that only notifies you when you still have cards due today.
* **In-App Updates (Android) & Auto-Updating PWA (iOS/Web):** Check and install signed APK releases directly from **Settings → Check for updates**.
* **Built-in Guide & AI Prompts:** One-tap copyable NotebookLM prompts for turning PDFs into Basic/Cloze flashcards.
* **Material 3 Theming & Adaptive Brand Logo:** System, Light, Dark, and pure AMOLED Black modes with theme-adaptive FlipMe logo across all tabs.

### Tech Stack
* **Android:** Kotlin 2.1, Jetpack Compose, Material 3, Room (SQLite), Hilt, Coil, DataStore
* **Web / iOS PWA:** Zero-build ES Modules, CSS3 Material 3 + 3D Flip, IndexedDB (`navigator.storage.persist()`), Service Worker, lazy-loaded `JSZip` + `sql.js` (WASM) for `.apkg`/`.zip`
* **CI/CD:** GitHub Actions — automated APK Releases (`.github/workflows/release-apk.yml`) & GitHub Pages PWA deploy (`.github/workflows/deploy-web.yml`)

### Build & Run Locally (Android)
```bash
./gradlew testDebugUnitTest assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`.

### Automated GitHub Releases (Signed APK)
Add these 4 **GitHub Repository Secrets** (`Settings → Secrets and variables → Actions`) for consistent APK signing across updates:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Push a version tag (e.g. `git tag v0.7.4 && git push origin v0.7.4`) to run tests, build the signed APK, and publish a GitHub Release.

---

## Tiếng Việt

**FlipMe** là ứng dụng học Flashcard lặp lại ngắt quãng (SRS) cho **Android** (Kotlin + Jetpack Compose + Material 3) và **iPhone / iPad / Web / PC** (PWA siêu nhẹ trên GitHub Pages), chạy **offline-first 100%** với thuật toán **FSRS-5**.

* **Bản Web / iOS PWA:** [https://hailmit.github.io/flipme/](https://hailmit.github.io/flipme/) *(trên iPhone mở bằng Safari → Chia sẻ → Thêm vào MH chính)*
* **Lịch sử phiên bản:** [CHANGELOG.md](CHANGELOG.md)

### Tính năng nổi bật (`v0.7.4`)
* **Thuật toán FSRS-5:** Tính lịch ôn khoa học trên cả Android & PWA, tự bỏ Tạm ẩn (Auto-Unbury) sang ngày mới, hiển thị khoảng cách ôn dự kiến ngay trên 4 nút (`Lại / Khó / Tốt / Dễ`).
* **Smart Quiz có trọng số (A/B/C/D):** Mở từ menu `⋮` của bất kỳ bộ thẻ nào — tự ưu tiên bốc thẻ **hay sai / mới / đang học** và giảm tần suất thẻ đã thuộc vững (`≥ 21 ngày`), báo Đúng/Sai tức thì và có nút **Ôn lại các câu vừa sai** ngay cuối phiên mà không ảnh hưởng lịch ôn FSRS-5.
* **Phát âm tự động (Text-to-Speech / TTS):** Nút loa `🔊` ngay trên thanh tiêu đề màn hình Học thẻ & Trắc nghiệm — chạy offline, tự nhận diện ngôn ngữ **Tiếng Anh / Tiếng Việt / Tiếng Nhật** và ưu tiên giọng đọc tự nhiên nhất trên thiết bị.
* **Thanh trượt Mục tiêu mỗi ngày (Daily Goal Slider):** Tự chọn mục tiêu học `5 → 100` thẻ/ngày (bước nhảy `5`, chọn nhanh `10 / 20 / 30 / 50`) đếm chính xác theo số thẻ duy nhất kèm thanh tiến độ mượt trên màn hình chính.
* **Lật thẻ 3D & Phím tắt PC:** Hiệu ứng lật 3D mượt mà khi chạm thẻ, thanh tiến độ phiên học, Hoàn tác (Undo), Gắn cờ màu (Flag), Tạm ẩn (Bury) và Tạm ngưng (Suspend). Trên máy tính hỗ trợ `Space` (lật), `1–4` (chấm điểm), `Ctrl+Z` (hoàn tác).
* **3 loại thẻ & Hỗ trợ ảnh:** *Basic*, *Basic (2 chiều)*, và *Cloze (Điền khuyết)* có nút **`[...] Đục lỗ`** 1 chạm (`{{c1::đáp án}}` hoặc `{{c1::đáp án::gợi ý}}`), hỗ trợ chọn ảnh từ máy (tự nén WebP/JPEG) trên **cả Android lẫn Web/iOS PWA**.
* **Phân nhóm bộ thẻ & Nhập/Xuất linh hoạt:**
  * **Gói `.zip` phân nhóm & Accordion:** Bỏ file `.zip` chứa nhiều file `.csv`/`.txt` để tự tạo cây **Bộ thẻ Cha → Bộ thẻ Con** (`▸ / ▾`), nổi bật thẻ cha đang mở và tự động gom các chủ đề khác.
  * **Anki `.apkg`:** Đọc trực tiếp trên **cả Android lẫn Web/iOS PWA** (tự giải nén thẻ, Cloze và ảnh media offline).
  * **`.csv` / `.tsv` / `.txt`:** Tự nhận diện `,`, `;`, Tab; hỗ trợ UTF-8 BOM, cột `Deck` (`Cha::Con`) và file Cloze 1 cột.
  * **Sao lưu & Khôi phục `.json` 2 chiều Android ↔ iOS/Web:** Xuất/nhập trọn bộ thẻ, tiến trình FSRS-5 và lịch sử Streak qua file `.json` thống nhất giữa các nền tảng, kèm xuất `.csv` cho từng bộ thẻ.
* **Kho bộ thẻ GitHub (Tự phân loại theo thư mục):**
  * Kết nối sẵn `Hailmit/flipme` (có thể đổi repo Public/Private bất kỳ).
  * Tự quét đệ quy `decks/**` (`.csv`, `.tsv`, `.txt`, `.apkg`, `.zip`), **tự động tạo Filter Chips theo thư mục con** (VD: `decks/Ngoai-ngu/`, `decks/Vo-thuat/`, `decks/Y-khoa/`), tìm kiếm nhanh và nhớ trạng thái **`✓ Đã tải`**.
* **Thống kê kiểu Forest (`7 ngày | 1 tháng | 1 năm`):**
  * Chuyển 3 khung thời gian, **Lịch nhiệt (Heatmap) 30 ngày**, tổng thời gian tập trung, chuỗi **Streak**, **Tỷ lệ nhớ (Retention %)** và **Phân bố theo chủ đề**.
* **Duyệt thẻ theo chủ đề:** Lọc theo bộ thẻ/chủ đề và trạng thái, gom nhóm trực quan theo từng tiêu đề chủ đề.
* **Nhắc học hàng ngày thông minh (Android):** Chọn giờ bằng Material 3 `TimePicker`, chỉ gửi thông báo khi hôm nay còn thẻ đến hạn.
* **Tự cập nhật ứng dụng:** Kiểm tra & cài đè APK ký cố định qua **GitHub Releases** trên Android; tự cập nhật ngầm trên Web/iOS PWA.
* **Hướng dẫn & Bộ Prompt AI tích hợp sẵn:** Copy 1 chạm các prompt chuẩn cho Google NotebookLM để chuyển sách PDF thành bộ thẻ Basic/Cloze.
* **4 giao diện Material 3 & Logo FlipMe tự thích ứng màu:** Hệ thống, Sáng, Tối và Đen tuyệt đối (AMOLED).

### Hướng dẫn nạp bộ thẻ lên Kho GitHub
Chỉ cần tạo thư mục con theo lĩnh vực bên trong [`decks/`](decks/) (VD: `decks/Ngoai-ngu/`, `decks/Vo-thuat/`, `decks/Y-khoa/`) và thả file `.csv`, `.tsv`, `.txt`, `.apkg` hoặc `.zip` vào — cả Android lẫn iOS PWA sẽ tự động hiển thị danh mục để tải về học offline!

### Build cục bộ (Android)
```bash
./gradlew testDebugUnitTest assembleDebug
```
File APK xuất tại `app/build/outputs/apk/debug/app-debug.apk`.
