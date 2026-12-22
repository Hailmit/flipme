# FlipMe — Android Flashcard SRS (FSRS-5)

**FlipMe** là ứng dụng học Flashcard lặp lại ngắt quãng (Spaced Repetition) trên Android xây dựng bằng **Kotlin + Jetpack Compose + Material 3**, tích hợp thuật toán **FSRS-5** và cơ sở dữ liệu **Room (Offline-first)**.

## Tính năng MVP hiện có
* **Quản lý Bộ thẻ phân cấp (Decks & Subdecks):** Hiển thị 3 bộ đếm màu (*Mới* – *Đang học* – *Cần ôn*), tùy chỉnh giới hạn thẻ/ngày và tỷ lệ ghi nhớ mục tiêu FSRS.
* **Màn hình học (Reviewer):** Giao diện tối giản, lật đáp án và đánh giá 4 mức (`Lại` / `Khó` / `Tốt` / `Dễ`) kèm dự báo khoảng cách ôn FSRS-5, hỗ trợ Undo, Flag, Bury và Suspend.
* **Thêm & Sửa thẻ (Note Editor):** Hỗ trợ *Basic* và *Basic (2 chiều)*, gắn tags và xem trước thẻ.
* **Duyệt thẻ (Card Browser):** Tìm kiếm nhanh và lọc theo trạng thái thẻ.
* **Thống kê (Statistics):** Tổng quan hôm nay, chuỗi ngày học (Streak), biểu đồ 7 ngày gần nhất và phân bố trạng thái thẻ.
* **Cài đặt & Backup:** Hỗ trợ 4 giao diện (*Hệ thống / Light / Dark / AMOLED Black*), xuất sao lưu JSON và **Nhập / Xuất hàng loạt bằng file `.csv`**.

## Định dạng file CSV để nạp thẻ
Hỗ trợ chuẩn RFC 4180 (có dấu phẩy trong ngoặc kép, nhiều dòng, UTF-8 BOM từ Excel/Google Sheets). Xem file mẫu [sample_cards.csv](sample_cards.csv):

```csv
Front,Back,Tags
"Serendipity","Sự tình cờ may mắn","ielts,vocab"
"Meticulous","Tỉ mỉ, cẩn thận","ielts,vocab"
```

Cách nạp trong app: tại màn hình **Bộ thẻ**, nhấn nút `⋮` của bộ thẻ bất kỳ → chọn **Nhập thẻ từ file CSV** và chọn file `.csv` trên điện thoại.

## Hướng dẫn mở & chạy dự án
1. Cài đặt **Android Studio** (phiên bản Ladybug trở lên, kèm JDK 17/21 và Android SDK 35).
2. Chọn **File → Open** và trỏ vào thư mục dự án `ankiclone`.
3. Chờ Gradle Sync hoàn tất, sau đó bấm **Run** trên máy ảo (Emulator) hoặc thiết bị Android 8.0+ (API 26+).
4. Để chạy Unit Test cho thuật toán FSRS-5: chuột phải vào `FsrsSchedulerTest.kt` → **Run**.
