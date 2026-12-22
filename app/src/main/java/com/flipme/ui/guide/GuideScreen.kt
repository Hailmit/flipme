package com.flipme.ui.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flipme.ui.theme.FlipMeColors
import kotlinx.coroutines.launch

private const val PROMPT_OUTLINE = """Chỉ dựa trên tài liệu đã chọn, hãy liệt kê danh sách các kiến thức quan trọng nhất đáng để học thuộc dưới dạng gạch đầu dòng đánh số (1, 2, 3...).
Ưu tiên:
1. Định nghĩa cốt lõi, nguyên lý, công thức hoặc mô hình (framework).
2. Điểm khác biệt giữa các khái niệm dễ nhầm lẫn.
3. Các ngoại lệ, lưu ý quan trọng hoặc câu hỏi ôn tập cuối chương (nếu có).

Tuyệt đối không thêm kiến thức bên ngoài tài liệu. Ghi ngắn gọn, rõ ràng bằng tiếng Việt."""

private const val PROMPT_BASIC_TABLE = """Chỉ dựa trên tài liệu đã chọn, hãy tạo bộ Flashcard ôn tập Active Recall và trình bày dưới dạng BẢNG (Table) gồm đúng 3 cột: Front | Back | Tags.
- Cột Front: 1 câu hỏi ngắn gọn, hỏi đúng 1 ý duy nhất.
- Cột Back: Câu trả lời súc tích kèm vị trí nguồn trong tài liệu (VD: [Chương 2 - Tr.45]).
- Cột Tags: 1–2 nhãn tiếng Việt không dấu hoặc tiếng Anh viết thường, phân cách bằng dấu phẩy (VD: chuong1,dinh_nghia)."""

private const val PROMPT_CLOZE_TABLE = """Chỉ dựa trên nội dung trong tài liệu đã chọn (tuyệt đối không thêm kiến thức bên ngoài), hãy tạo bộ thẻ Flashcard dạng Cloze Deletion (điền khuyết) để học theo phương pháp Active Recall và trình bày dưới dạng BẢNG (Table) gồm đúng 3 cột: Front | Back | Tags.

Quy tắc bắt buộc:
- Cột Front: Viết 1 câu khẳng định hoàn chỉnh, súc tích (dưới 30 từ), trong đó bọc ĐÚNG 1–2 từ khóa cốt lõi nhất bằng cú pháp {{c1::từ khóa}} hoặc {{c2::từ khóa}}. Nếu khó đoán ngữ cảnh, thêm gợi ý dạng {{c1::từ khóa::gợi ý}}.
- Cột Back: Ghi chú giải thích ngắn gọn (nếu cần) và bắt buộc ghi vị trí nguồn (VD: [Chương 2 - Tr.45]).
- Cột Tags: 1–2 nhãn không dấu viết thường, phân cách bằng dấu phẩy (VD: chuong1,cloze).
- Không dùng in đậm/nghiêng bên trong dấu ngoặc {{c1::...}}."""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideScreen(
    onBack: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun copyPrompt(label: String, content: String) {
        clipboard.setText(AnnotatedString(content))
        scope.launch {
            snackbarHostState.showSnackbar("Đã copy $label!")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = {
                    Text("Hướng dẫn & Prompt AI", fontWeight = FontWeight.Bold)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            GuideSectionCard(
                stepBadge = "BƯỚC 1",
                title = "Tìm tài liệu & Bộ thẻ có sẵn"
            ) {
                BulletItem("Kho bộ thẻ Anki cộng đồng (miễn phí): Truy cập ankiweb.net/shared/decks, tải file đuôi .apkg về điện thoại → trong FlipMe bấm nút + → Nhập bộ thẻ Anki (.apkg) (hỗ trợ cả ảnh và thẻ Cloze).")
                BulletItem("Tự làm thẻ từ sách PDF / Slide: Tải từng chương PDF (10–25 trang/lần) lên Google NotebookLM (notebooklm.google.com) để tạo thẻ chính xác, có trích dẫn nguồn trang chống AI bịa kiến thức.")
            }

            GuideSectionCard(
                stepBadge = "BƯỚC 2",
                title = "Bộ Prompt chuẩn cho NotebookLM"
            ) {
                Text(
                    text = "Mẹo chống lỗi mất xuống dòng: Yêu cầu xuất dạng BẢNG (Table) → Copy dán vào Google Sheets / Excel → chọn File → Download → CSV (.csv) → nhập vào FlipMe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                PromptCopyCard(
                    title = "Prompt 1: Lọc ý trọng tâm trước (Outline)",
                    description = "Dùng trước cho chương dài để bạn chọn đúng phần quan trọng cần học.",
                    prompt = PROMPT_OUTLINE,
                    onCopy = { copyPrompt("Prompt lọc trọng tâm", PROMPT_OUTLINE) }
                )

                PromptCopyCard(
                    title = "Prompt 2: Tạo thẻ Hỏi–Đáp (Basic) dạng Bảng",
                    description = "Xuất bảng Front | Back | Tags nạp thẳng vào Google Sheets → CSV.",
                    prompt = PROMPT_BASIC_TABLE,
                    onCopy = { copyPrompt("Prompt thẻ Basic", PROMPT_BASIC_TABLE) }
                )

                PromptCopyCard(
                    title = "Prompt 3: Tạo thẻ Điền khuyết (Cloze) dạng Bảng",
                    description = "Tự tạo cú pháp {{c1::...}} — FlipMe tự nhận diện và tách thẻ Cloze khi nhập CSV.",
                    prompt = PROMPT_CLOZE_TABLE,
                    onCopy = { copyPrompt("Prompt thẻ Cloze", PROMPT_CLOZE_TABLE) }
                )
            }

            GuideSectionCard(
                stepBadge = "BƯỚC 3",
                title = "Tạo & Nhập thẻ trong FlipMe"
            ) {
                BulletItem("Thẻ Basic: Mặt trước (Câu hỏi) → Mặt sau (Đáp án). Có thể bấm Thêm ảnh để chèn ảnh từ thư viện máy (tự nén WebP offline).")
                BulletItem("Thẻ Basic (2 chiều): Tự sinh 2 thẻ xuôi & ngược — cực hợp học từ vựng ngoại ngữ.")
                BulletItem("Thẻ Cloze (Điền khuyết): Chọn loại Cloze → bôi đen từ khóa trong câu rồi bấm nút [...] Đục lỗ. Có thể thêm gợi ý dạng {{c1::FSRS::tên thuật toán}}.")
                BulletItem("Nhập hàng loạt từ CSV: Tại màn hình Bộ thẻ, bấm nút ⋮ ở bộ thẻ đích → Nhập thẻ từ file CSV. Hỗ trợ 3 cột (Front,Back,Tags) hoặc 5 cột (thêm FrontImage,BackImage là URL ảnh).")
            }

            GuideSectionCard(
                stepBadge = "BƯỚC 4",
                title = "Học hiệu quả với FSRS-5 & Lật thẻ 3D"
            ) {
                BulletItem("3 màu bộ đếm: Xanh dương (Thẻ mới) • Cam (Đang học) • Xanh lá (Cần ôn hôm nay).")
                BulletItem("Lật thẻ 3D: Chạm trực tiếp vào thẻ hoặc bấm Lật thẻ để xem đáp án; có thể chạm lại để lật qua lại kiểm tra câu hỏi.")
                BulletItem("Chấm điểm trung thực 4 mức: Lại (quên, học lại ngay) • Khó (nhớ vất vả) • Tốt (nhớ bình thường — nên dùng nhiều nhất) • Dễ (quá dễ, giãn lịch xa).")
                BulletItem("Lọc thẻ ngay khi học: Gặp thẻ do AI tạo bị thừa hoặc dở, bấm ⋮ góc trên phải → Tạm ngưng (Suspend) hoặc Sửa thẻ ngay lập tức.")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun GuideSectionCard(
    stepBadge: String,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = FlipMeColors.NewBlue.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = stepBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = FlipMeColors.NewBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun BulletItem(text: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PromptCopyCard(
    title: String,
    description: String,
    prompt: String,
    onCopy: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(10.dp)
                )
            }
            FilledTonalButton(
                onClick = onCopy,
                modifier = Modifier.align(Alignment.End)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Prompt")
            }
        }
    }
}
