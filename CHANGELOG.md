# Changelog — FlipMe

Tất cả các thay đổi đáng chú ý của dự án **FlipMe** (Android & Web/iOS PWA) đều được ghi nhận tại đây.

## [0.7.4] - 2026-12-23
### Added
- **Đồng bộ chuẩn Backup / Khôi phục JSON chéo Android ↔ Web/iOS PWA (`v2`):** Sao lưu JSON trên Android nay xuất đầy đủ cả 4 bảng (`decks`, `notes`, `cards` kèm tiến trình FSRS-5, `reviewLogs` kèm lịch sử & Streak) và thêm nút **Khôi phục từ file Backup JSON** trong Cài đặt Android — chuyển dữ liệu qua lại 2 chiều giữa Android và iPhone/Web hoàn chỉnh.

### Fixed
- **Duyệt thẻ lọc theo Bộ thẻ Cha (Android & Web/iOS PWA):** Bấm vào chip bộ thẻ cha trong tab Duyệt thẻ nay tự động hiển thị đầy đủ thẻ của tất cả nhóm con bên trong thay vì trả về 0 thẻ.
- **Sửa thẻ trên PWA (`saveNote`):** Cập nhật đúng `deckId` khi đổi bộ thẻ và tự động sinh thêm thẻ nếu bổ sung lỗ Cloze `{{c2::...}}` mới.
- **Tự động bỏ Tạm ẩn (Auto-Unbury) sang ngày mới trên Android:** Các thẻ bấm *"Tạm ẩn hôm nay (Bury)"* sẽ tự động hiện lại vào ngày hôm sau.
- **Đếm số thẻ duy nhất trong phiên học (`reviewedInSession`):** Thanh tiến độ và thông báo *"Bạn đã ôn X thẻ"* lúc kết thúc phiên học trên cả Android & PWA nay đếm theo số thẻ duy nhất thay vì số lượt bấm chấm điểm.

## [0.7.3] - 2026-12-23
### Fixed
- **Sửa lỗi đếm trùng số thẻ đã học (Android & Web/iOS PWA):** Mục tiêu hôm nay (`Mục tiêu hôm nay: X / Y thẻ`) và biểu đồ Thống kê (`7 ngày | 1 tháng | 1 năm`) nay đếm chính xác theo **số thẻ duy nhất (`distinct cardId`)** thay vì đếm số lần bấm chấm điểm/lật lặp lại của cùng 1 thẻ trong ngày.

## [0.7.2] - 2026-12-22
### Changed
- **Nổi bật bộ thẻ Cha đang mở (Android & Web/iOS PWA):** Bộ thẻ cha khi mở rộng được nhấn bằng viền sáng & nền nhấn theo màu chủ đạo, trong khi các nhóm con giữ nguyên kiểu thẻ sạch sẽ như cũ.
- **Tự động thu gọn chủ đề khác (Accordion):** Khi nhấn mở một bộ thẻ cha mới, bộ thẻ cha đang mở trước đó sẽ tự động gom lại cho danh sách luôn gọn gàng.

## [0.7.1] - 2026-12-22
### Added
- **Smart Quiz có trọng số (Android & Web/iOS PWA):** Chế độ Trắc nghiệm nhanh nay tự ưu tiên bốc thẻ **hay sai (`lapses > 0`) / đang học / đến hạn / thẻ mới** và **giảm mạnh tần suất các thẻ đã thuộc vững (`≥ 21 ngày`)**.
- **Ôn lại các câu vừa sai ngay sau Quiz (Android & Web/iOS PWA):** Màn hình tổng kết Quiz tự hiện nút **`Ôn lại X câu vừa sai`** để làm lại ngay đúng các câu vừa trả lời sai với thứ tự đáp án được trộn mới.
- **Đồng bộ 100% tính năng cho Web/iOS PWA (`v14`):** Thêm **chọn ảnh từ máy** (tự nén WebP/JPEG) trong màn hình Thêm/Sửa thẻ cho cả mặt trước & mặt sau, và thêm nút **Xuất file CSV** (`UTF-8 BOM`) trong menu `⋮` của từng bộ thẻ.

## [0.7.0] - 2026-12-22
### Added
- **Phát âm tự động (Text-to-Speech / TTS):** Thêm nút loa `🔊` ngay trên thanh tiêu đề màn hình Học thẻ & Trắc nghiệm (cả Android & Web/iOS PWA), hoạt động 100% offline và tự nhận diện ngôn ngữ **Tiếng Nhật (JA) / Tiếng Việt (VI) / Tiếng Anh (EN)**.
- **Chế độ Trắc nghiệm nhanh (Quick Quiz A/B/C/D):** Mở từ menu `⋮` của bất kỳ bộ thẻ nào (*"Trắc nghiệm nhanh (A/B/C/D)"*), tự trộn tối đa 20 thẻ + sinh 3 đáp án nhiễu từ các thẻ khác, báo Đúng/Sai tức thì (Xanh/Đỏ) kèm tổng kết điểm mà không ảnh hưởng lịch ôn FSRS-5.

### Changed
- **UX cây bộ thẻ trực quan hơn:** Nhấn vào thanh bộ thẻ cha (có nhóm con) sẽ chỉ **đóng / mở danh sách nhóm con** thay vì nhảy thẳng vào học; nhấn vào từng nhóm con mới mở màn hình học (vẫn giữ tùy chọn *"Học trộn tất cả nhóm con"* trong menu `⋮` trên cả Android & Web/iOS PWA).

## [0.6.8] - 2026-12-22
### Added
- **Mục tiêu học mỗi ngày dạng thanh trượt (Daily Goal Slider):** Thay thế bộ đếm tổng *"Cần học hôm nay"* bằng thẻ tiến độ **`Mục tiêu hôm nay: X / Y thẻ`** có thanh tiến độ mượt (tự chuyển xanh khi đạt mục tiêu), cho phép kéo thanh trượt `5 → 100` (bước nhảy `5`) hoặc chọn nhanh `10 / 20 / 30 / 50` trên cả Android và Web/iOS PWA.

## [0.6.7] - 2026-12-22
### Changed
- **Logo thương hiệu FlipMe mới (tự thích ứng theo Theme):** Thêm biểu tượng FlipMe (2 tam giác đối xứng + mũi tên lật cong) ngay cạnh tên `FlipMe` trên thanh tiêu đề cho cả Android và Web/iOS PWA, tự đổi màu phù hợp với giao diện Sáng / Tối / AMOLED.
- Đồng bộ biểu tượng mới cho icon ứng dụng Android (`ic_launcher_foreground.xml`) và icon PWA (`web/icon.svg`).

## [0.6.6] - 2026-12-22
### Added
- **Import gói phân nhóm `.zip`:** Tự động quét file `.zip` trong thư mục `decks/` trên GitHub và thêm nút nhập `.zip` từ máy (cả Android & Web/iOS PWA); tự giải nén thành cây **Bộ thẻ Cha → Bộ thẻ Con**.
- **Hỗ trợ cột `Deck` (`Cha::Con`)** trong file `.csv` / `.txt`.
- **Thu gọn / Mở rộng cây bộ thẻ (`▸ / ▾`)** trên màn hình Bộ thẻ.

## [0.6.5] - 2026-12-22
### Added
- **Màn hình Thống kê kiểu Forest** (Android & PWA): chuyển khung thời gian `7 ngày | 1 tháng | 1 năm`, **Lịch nhiệt (Heatmap) 30 ngày**, tổng thời gian tập trung, **Tỷ lệ ghi nhớ (Retention %)** và **Phân bố theo chủ đề**.

## [0.6.4] - 2026-12-22
### Changed
- **Tối ưu giao diện Web/PWA trên máy tính:** khung đọc `680px` có viền mảnh, hiệu ứng hover chuột, thanh cuộn mảnh, phím tắt bàn phím khi học (`Space` lật thẻ, `1–4` chấm điểm, `Ctrl+Z` hoàn tác).
- **Duyệt thẻ phân nhóm theo chủ đề:** thêm bộ lọc chủ đề và gom nhóm thẻ theo từng bộ thẻ (Android & PWA).
- Cập nhật thông tin footer ứng dụng thành `FlipMe - HaiLM - FSRS`.

## [0.6.3] - 2026-12-22
### Changed
- **Web / iOS PWA:** Nâng cấp giao diện & thay toàn bộ emoji bằng **Material Design 3 SVG Icons**, thanh pill active ở Bottom Navigation Bar, lưu trạng thái **`✓ Đã tải`** bền vững cho các bộ thẻ tải từ GitHub.
- **Android:** Đặt mặc định GitHub Repo là `Hailmit/flipme` và đồng bộ trạng thái **`✓ Đã tải`**.

## [0.6.2] - 2026-12-22
### Added
- **Tự động phân loại bộ thẻ trên GitHub theo thư mục con** (`decks/<Lĩnh-vực>/...`) bằng GitHub Trees API, kèm **Filter Chips** theo lĩnh vực và ô tìm kiếm nhanh (Android & PWA).

## [0.6.1] - 2026-12-22
### Added
- **Nhắc học hàng ngày thông minh (Android):** Dùng `AlarmManager` + Material 3 `TimePicker`, chỉ gửi thông báo khi hôm nay còn thẻ đến hạn.
- **Web / iOS PWA:** Khởi tạo phiên bản PWA chạy trên Safari iOS / Chrome / Desktop (IndexedDB + Persistent Storage + Service Worker offline + đọc `.apkg` trực tiếp bằng `JSZip` & `sql.js`).

## [0.6.0] - 2026-12-22
### Changed
- Tinh gọn toàn bộ UI/UX: thêm thẻ *"Cần học hôm nay + Học ngay"*, Bottom Sheet cho nút `+`, thanh tiến độ phiên học `3dp`, nút chấm điểm tonal dịu mắt, Segmented Button chọn Theme trong Cài đặt.

## [0.5.0 – 0.5.2] - 2026-12-22
### Added
- **Kho bộ thẻ GitHub** (tự quét `.csv`, `.tsv`, `.txt`, `.apkg`) và **Tự kiểm tra / Cập nhật APK qua GitHub Releases** (kèm cấu hình ký số cố định Release Signing & GitHub Actions).
- Fix lỗi khoảng trống thừa ở thanh tiêu đề (`WindowInsets`) trên cả 4 tab.
- Hỗ trợ file `.txt` Anki Tab-separated và file Cloze 1 cột.

## [0.1.0 – 0.4.0] - 2026-12-22
### Added
- Khởi tạo ứng dụng Android **FlipMe** (`com.flipme`) bằng Kotlin + Jetpack Compose + Material 3 + Room + Hilt.
- Thuật toán **FSRS-5** thuần Kotlin kèm bộ Unit Test.
- **3D Flip Animation**, **Cloze Deletion** (nút `[...] Đục lỗ`), chèn ảnh mặt trước/sau, **Import Anki `.apkg`**, **Import/Export CSV**, **Backup JSON**, và màn hình **Hướng dẫn & Prompt AI** tích hợp sẵn.
