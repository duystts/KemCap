# Local AI (Ollama) & Knowledge Distillation Kit — English 1-1

Bộ công cụ **100% miễn phí** giúp chạy trợ lý AI local cho website trên máy **8 GB RAM (CPU)** và chưng cất (Knowledge Distillation) từ Teacher Model mạnh sang Student Model nhỏ (`Qwen2.5-1.5B-Instruct` / `Qwen2.5-3B-Instruct`).

---

## 1. Chạy Ollama local trên Windows (8 GB RAM)

1. Cài đặt Ollama tại: https://ollama.com/download
2. Tải 2 model tối ưu cho 8 GB RAM:
   ```powershell
   ollama pull qwen2.5:3b
   ollama pull granite-embedding:278m
   ```
   *(Nếu muốn nhẹ hơn nữa khi demo nhiều ứng dụng cùng lúc, dùng `qwen2.5:1.5b` hoặc model đã chưng cất ở Bước 3).*
3. Khởi động backend với profile `local` (mặc định bật `AI_PROVIDER=ollama`):
   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
4. Đăng nhập Admin -> **Kiến thức AI (RAG)** -> bấm **Tạo lại embedding** để sinh vector cho 8 tài liệu hướng dẫn có sẵn.

---

## 2. Sinh dữ liệu chưng cất từ Teacher Model (Free)

Script `generate_teacher_dataset.py` sinh tập train/eval dạng **ChatML JSONL** cho đúng 3 tác vụ của hệ thống:
1. **Kế hoạch học tập từ test đầu vào** (trả JSON khớp `AiLearningPlanDto`).
2. **RAG hỏi đáp website** (chỉ trả lời bám sát `TÀI LIỆU CUNG CẤP`, không bịa).
3. **Trợ lý từ vựng CEFR-J** (trả JSON khớp `VocabCardDto` kèm `miniQuiz`).

- Chạy thử nhanh (không cần API key):
  ```powershell
  python ai-distillation/generate_teacher_dataset.py --dry-run --out ai-distillation/data
  ```
- Sinh 1.000+ mẫu bằng **Gemini API free tier**:
  ```powershell
  $env:GEMINI_API_KEY="YOUR_FREE_GEMINI_KEY"
  python ai-distillation/generate_teacher_dataset.py --provider gemini --count 300 --out ai-distillation/data
  ```

---

## 3. Chưng cất bằng Unsloth QLoRA trên Google Colab / Kaggle (GPU T4 Free)

1. Mở Google Colab (chọn Runtime -> **T4 GPU**) hoặc Kaggle Notebook.
2. Upload `ai-distillation/data/train.jsonl` và chạy từng cell trong `train_unsloth_qlora.py`.
3. Script mặc định fine-tune **`unsloth/Qwen2.5-1.5B-Instruct-bnb-4bit`** (QLoRA `r=16`, 4-bit) trong ~20–35 phút và xuất ra file GGUF lượng tử hóa **`english-platform-tutor-q4_k_m.gguf`** (~1.0 GB).

---

## 4. Nạp model đã chưng cất vào Ollama & bật trong App

1. Tải file `.gguf` về thư mục `ai-distillation/`.
2. Tạo model Ollama từ `Modelfile`:
   ```powershell
   cd ai-distillation
   ollama create english-tutor -f Modelfile
   ```
3. Đổi biến môi trường `AI_CHAT_MODEL=english-tutor` khi chạy backend:
   ```powershell
   $env:AI_CHAT_MODEL="english-tutor"
   cd ..\backend
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```

---

## 5. Đánh giá & So sánh cho báo cáo đồ án

Chạy benchmark so sánh **Base (`qwen2.5:1.5b` / `qwen2.5:3b`)** vs **Distilled (`english-tutor`)**:

```powershell
python ai-distillation/evaluate_ollama.py --models qwen2.5:1.5b english-tutor --eval ai-distillation/data/eval.jsonl
```

Chỉ số đo được:
- **JSON Validity Rate (%)**: Tỷ lệ trả JSON hợp lệ đúng schema cho Lộ trình & Từ vựng.
- **RAG Groundedness**: Không bịa thông tin ngoài tài liệu cung cấp.
- **Latency (s) & Speed (tokens/s)**: Tốc độ thực tế trên máy 8 GB RAM CPU.
