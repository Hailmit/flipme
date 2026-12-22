# FlipMe — Android Flashcard SRS (FSRS-5)

> **[English](#english)** | **[Tiếng Việt](#tiếng-việt)**

A lightweight, offline-first Android flashcard app built with **Kotlin + Jetpack Compose + Material 3**, powered by the **FSRS-5** spaced repetition algorithm, **3D card flip animations**, **Cloze Deletion**, **Anki `.apkg` / CSV / TXT import**, **GitHub Offline Deck Library**, and **In-App Updates via GitHub Releases**.

---

## English

### Key Features (`v0.6.1`)
* **FSRS-5 Spaced Repetition:** Pure-Kotlin FSRS-5 scheduler with live interval previews (`Again / Hard / Good / Easy`), intraday learning steps, configurable daily caps, and desired retention.
* **3D Flip Animation:** Smooth 3D card flip (`rotationY` with perspective) — tap anywhere on the card to flip back and forth, with session progress bar, Undo, Flags, Bury, and Suspend.
* **3 Note Types + Image Support:**
  * *Basic* & *Basic (Reversed)*
  * *Cloze Deletion* (`{{c1::answer}}` and `{{c1::answer::hint}}`) with one-tap `[...]` Cloze button in the editor.
  * Attach local images (auto-compressed to offline WebP) or online image URLs.
* **Flexible Data Import & Export:**
  * Import **Anki `.apkg`** decks (including embedded images and Cloze notes).
  * Import **`.csv` / `.tsv` / `.txt`** (auto-detects `,`, `;`, or Tab; handles UTF-8 BOM, Anki `#separator:` headers, and 1-column Cloze lines).
  * Export decks to `.csv` and full offline backup to `.json`.
* **GitHub Offline Deck Library & In-App Updater:**
  * Connect any public or private GitHub repo (`owner/repo`) to auto-scan `decks/` (`.csv`, `.tsv`, `.txt`, `.apkg`) and download selected decks for 100% offline study.
  * Check and install new APK releases directly inside **Settings → Check for updates**.
* **Smart Daily Study Reminder:** Configurable daily reminder with Material 3 `TimePicker` that only notifies you if you still have cards due today.
* **Built-in Guide & AI Prompts:** One-tap copyable NotebookLM prompts for turning PDFs into Basic/Cloze flashcards.
* **Material 3 Theming:** System, Light, Dark, and pure AMOLED Black modes.

### Project Tech Stack
* **Language & UI:** Kotlin 2.1, Jetpack Compose, Material 3
* **Architecture:** Clean Architecture + MVVM (`StateFlow`)
* **Database & Preferences:** Room (SQLite, offline-first) + Jetpack DataStore
* **DI & Image Loading:** Hilt + Coil Compose
* **CI/CD:** GitHub Actions (`.github/workflows/release-apk.yml`)

### Build & Run Locally
1. Open the project in **Android Studio** (JDK 17, Android SDK 35) or build via CLI:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
2. The generated APK is located at `app/build/outputs/apk/debug/app-debug.apk`.

### Automated GitHub Releases (Signed APK)
To enable consistent APK signing for seamless in-app updates, add these 4 **GitHub Repository Secrets** (`Settings → Secrets and variables → Actions`):
* `KEYSTORE_BASE64` — Base64-encoded `.jks` keystore file
* `KEYSTORE_PASSWORD` — Keystore password
* `KEY_ALIAS` — Signing key alias
* `KEY_PASSWORD` — Key password

Push a version tag (e.g. `git tag v0.6.1 && git push origin v0.6.1`) to automatically run tests, build the signed APK, and publish a GitHub Release.

---

## Tiếng Việt

**FlipMe** là ứng dụng học Flashcard lặp lại ngắt quãng (SRS) trên Android theo hướng **gọn nhẹ – mượt – offline-first**, xây dựng bằng **Kotlin + Jetpack Compose + Material 3**, tích hợp thuật toán **FSRS-5**.

### Tính năng nổi bật (`v0.6.1`)
* **Thuật toán FSRS-5:** Tự động tính lịch ôn tối ưu, hiển thị khoảng cách ôn dự kiến ngay trên 4 nút (`Lại / Khó / Tốt / Dễ`), tùy chỉnh giới hạn thẻ/ngày và tỷ lệ ghi nhớ mục tiêu.
* **Hiệu ứng lật thẻ 3D (Flip Animation):** Chạm trực tiếp vào thẻ để lật 3D mượt mà, thanh tiến độ phiên học, Hoàn tác (Undo), Gắn cờ màu (Flag), Tạm ẩn (Bury) và Tạm ngưng (Suspend).
* **3 loại thẻ & Hỗ trợ ảnh:**
  * *Basic* & *Basic (2 chiều)*
  * *Cloze (Điền khuyết)* với nút **`[...] Đục lỗ`** 1 chạm khi bôi đen từ khóa (`{{c1::đáp án}}` hoặc `{{c1::đáp án::gợi ý}}`).
  * Chèn ảnh mặt trước/sau từ thư viện máy (tự nén WebP offline) hoặc qua URL.
* **Nhập / Xuất dữ liệu đa dạng:**
  * Nhập bộ thẻ **Anki `.apkg`** (tự giải nén thẻ, Cloze và ảnh media).
  * Nhập **`.csv` / `.tsv` / `.txt`** (tự nhận diện dấu `,`, `;`, Tab; hỗ trợ UTF-8 BOM, file `.txt` từ Anki và file Cloze 1 cột).
  * Xuất bộ thẻ ra `.csv` và sao lưu toàn bộ dữ liệu ra `.json`.
* **Kho bộ thẻ GitHub & Tự cập nhật APK:**
  * Kết nối repo GitHub (`username/repo`) để tự động quét mọi file `.csv`, `.tsv`, `.txt`, `.apkg` trong thư mục `decks/` và chọn tải về học **offline 100%**.
  * Kiểm tra và cài đặt bản cập nhật APK mới trực tiếp trong **Cài đặt → Kiểm tra cập nhật**.
* **Nhắc học hàng ngày thông minh:** Chọn giờ nhắc bằng `TimePicker` và chỉ gửi thông báo khi hôm nay còn thẻ đến hạn.
* **Hướng dẫn & Bộ Prompt AI tích hợp sẵn:** Copy 1 chạm các prompt chuẩn cho Google NotebookLM để chuyển sách PDF thành bộ thẻ Basic/Cloze.
* **4 giao diện Material 3:** Theo hệ thống, Sáng, Tối và Đen tuyệt đối (AMOLED).

### Hướng dẫn nạp dữ liệu & đóng góp bộ thẻ
* Thêm trực tiếp file `.csv`, `.tsv`, `.txt` hoặc `.apkg` vào thư mục [`decks/`](decks/) trên GitHub (có thể khai báo thêm mô tả đẹp trong [`decks/catalog.json`](decks/catalog.json) nếu muốn).
* Xem file mẫu CSV tại [`sample_cards.csv`](sample_cards.csv).
* Mở **FlipMe** → bấm biểu tượng **Đám mây tải xuống** → nhập `username/repo` → bấm **Tải về học**.

### Hướng dẫn build cục bộ
1. Mở thư mục dự án bằng **Android Studio** (JDK 17, Android SDK 35) hoặc chạy lệnh:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
2. File APK được xuất tại `app/build/outputs/apk/debug/app-debug.apk`.
