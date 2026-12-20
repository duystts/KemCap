"""Sinh tập dữ liệu ChatML JSONL từ Teacher Model (hoặc dry-run mẫu) cho 3 tác vụ của app."""

import argparse
import json
import os
import random
import urllib.request
from pathlib import Path

SYSTEM_PLAN = (
    "Bạn là chuyên gia thiết kế lộ trình học tiếng Anh 1 kèm 1. Dựa trên kết quả test đầu "
    "vào, hãy trả về DUY NHẤT JSON hợp lệ (không markdown) theo schema: "
    '{"summary":"tóm tắt 1-2 câu tiếng Việt","milestones":[{"title":"...",'
    '"duration":"Tuần 1-2","focusSkills":["..."],"activities":["..."],'
    '"vocabFocus":["..."]}],"studyTips":["..."]}. Tạo 3 đến 4 chặng thực tế.'
)

SYSTEM_RAG = (
    "Bạn là trợ lý hỗ trợ của nền tảng học tiếng Anh 1 kèm 1. Chỉ trả lời dựa trên TÀI LIỆU "
    "CUNG CẤP dưới đây bằng tiếng Việt ngắn gọn, rõ ràng, thân thiện. Nếu tài liệu không "
    "đề cập, hãy nói rõ là chưa có thông tin và gợi ý liên hệ giáo vụ; không bịa đặt."
)

SYSTEM_VOCAB = (
    "Bạn là trợ lý từ vựng tiếng Anh cho người Việt. Trả về DUY NHẤT JSON hợp lệ (không "
    'markdown) theo schema: {"partOfSpeech":"noun|verb|adj|...","ipa":"/.../",'
    '"meaningVi":"nghĩa tiếng Việt ngắn gọn","definitionEn":"short English '
    'definition","examples":[{"en":"...","vi":"..."}],"collocations":'
    '["..."],"studyTip":"mẹo ghi nhớ ngắn","miniQuiz":{"question":"...",'
    '"options":["A","B","C","D"],"correctIndex":0}}.'
)

SEED_EXAMPLES = [
    {
        "task": "plan",
        "system": SYSTEM_PLAN,
        "user": (
            "Kết quả test đầu vào:\n"
            "- Trình độ hiện tại: A2 -> Mục tiêu: B1\n"
            "- Mức từ vựng CEFR-J: A2\n"
            "- Điểm kỹ năng: LISTENING=A2, READING=B1, GRAMMAR_VOCAB=A2\n"
            "- Chủ đề yếu: Thì hiện tại hoàn thành, Giới từ\n"
            "- Từ chưa biết: resilient, collaborate, deadline\n"
            "- Thời gian học mỗi tuần: 5 giờ.\n"
            "- Mục tiêu thêm của học viên: Giao tiếp công việc"
        ),
        "assistant": json.dumps(
            {
                "summary": "Lộ trình 8 tuần nâng từ A2 lên B1 tập trung sửa thì hiện tại hoàn thành, giới từ và từ vựng công việc với 5 giờ/tuần.",
                "milestones": [
                    {
                        "title": "Chặng 1: Củng cố ngữ pháp nền tảng",
                        "duration": "Tuần 1-2",
                        "focusSkills": ["Ngữ pháp & Từ vựng"],
                        "activities": [
                            "Ôn phân biệt thì quá khứ đơn và hiện tại hoàn thành",
                            "Luyện 20 câu điền giới từ chỉ thời gian/nơi chốn mỗi buổi",
                        ],
                        "vocabFocus": ["schedule", "deadline"],
                    },
                    {
                        "title": "Chặng 2: Mở rộng từ vựng công việc",
                        "duration": "Tuần 3-5",
                        "focusSkills": ["Từ vựng", "Đọc"],
                        "activities": [
                            "Đọc email công việc ngắn và gạch chân cụm từ mới",
                            "Đặt 3 câu mỗi ngày với các từ chưa biết",
                        ],
                        "vocabFocus": ["resilient", "collaborate"],
                    },
                    {
                        "title": "Chặng 3: Phản xạ Nghe - Nói 1 kèm 1",
                        "duration": "Tuần 6-8",
                        "focusSkills": ["Nghe", "Nói"],
                        "activities": [
                            "Thực hành hội thoại tình huống họp nhóm với giáo viên",
                            "Nghe chép chính tả 15 phút/ngày",
                        ],
                        "vocabFocus": ["confirm", "feedback"],
                    },
                ],
                "studyTips": [
                    "Chia 5 giờ/tuần thành 5 buổi x 60 phút để duy trì phản xạ.",
                    "Ôn lại từ mới theo chu kỳ 1 ngày - 3 ngày - 7 ngày.",
                ],
            },
            ensure_ascii=False,
        ),
    },
    {
        "task": "rag",
        "system": SYSTEM_RAG,
        "user": (
            "TÀI LIỆU CUNG CẤP:\n"
            "[1] Chính sách hủy và đổi buổi học: Học viên có thể hủy hoặc đổi lịch buổi học đã đặt "
            "trước thời hạn cutoff quy định (mặc định tối thiểu 12 giờ trước giờ học) để được hoàn lại 1 buổi vào gói học.\n\n"
            "CÂU HỎI: Nếu mình hủy buổi học trước 15 tiếng thì có mất buổi không?"
        ),
        "assistant": (
            "Không mất buổi ạ. Theo chính sách hủy và đổi buổi học, nếu bạn hủy trước thời hạn cutoff "
            "(tối thiểu 12 giờ trước giờ học), hệ thống sẽ hoàn lại 1 buổi vào gói học của bạn."
        ),
    },
    {
        "task": "rag",
        "system": SYSTEM_RAG,
        "user": (
            "TÀI LIỆU CUNG CẤP:\n"
            "[1] Gói học và ưu đãi giảm giá nhiều tháng: Khi gói học có cấu hình ưu đãi đăng ký nhiều tháng "
            "(ví dụ 3 tháng -10%, 6 tháng -15%), số buổi học và thời hạn sử dụng sẽ tự động nhân theo số tháng và áp dụng mức giá đã chiết khấu.\n\n"
            "CÂU HỎI: Website có cho mượn laptop miễn phí không?"
        ),
        "assistant": (
            "Hiện trong tài liệu hướng dẫn của website chưa có thông tin về việc cho mượn laptop. "
            "Bạn vui lòng gửi yêu cầu tại mục Tư vấn để giáo vụ hỗ trợ trực tiếp nhé."
        ),
    },
    {
        "task": "vocab",
        "system": SYSTEM_VOCAB,
        "user": 'Giải thích từ tiếng Anh: "resilient" (mức CEFR-J hệ thống: B2, trình độ người học: B1).',
        "assistant": json.dumps(
            {
                "partOfSpeech": "adjective",
                "ipa": "/rɪˈzɪl.jənt/",
                "meaningVi": "kiên cường, nhanh chóng hồi phục sau khó khăn",
                "definitionEn": "able to recover quickly from difficult conditions",
                "examples": [
                    {
                        "en": "She stayed resilient despite failing her first mock test.",
                        "vi": "Cô ấy vẫn kiên cường dù trượt bài thi thử đầu tiên.",
                    }
                ],
                "collocations": ["resilient mindset", "economically resilient"],
                "studyTip": "Nhớ tiền tố re- (trở lại) như lò xo bật lại sau khi bị nén.",
                "miniQuiz": {
                    "question": "Which word is closest in meaning to 'resilient'?",
                    "options": ["Fragile", "Adaptable & strong", "Careless", "Silent"],
                    "correctIndex": 1,
                },
            },
            ensure_ascii=False,
        ),
    },
]


def call_gemini(api_key: str, model: str, system_prompt: str, user_prompt: str) -> str:
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={api_key}"
    payload = {
        "systemInstruction": {"parts": [{"text": system_prompt}]},
        "contents": [{"role": "user", "parts": [{"text": user_prompt}]}],
        "generationConfig": {"temperature": 0.4},
    }
    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=60) as resp:
        data = json.loads(resp.read().decode("utf-8"))
        return data["candidates"][0]["content"]["parts"][0]["text"].strip()


def to_chatml(example: dict) -> dict:
    return {
        "task": example["task"],
        "messages": [
            {"role": "system", "content": example["system"]},
            {"role": "user", "content": example["user"]},
            {"role": "assistant", "content": example["assistant"]},
        ],
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--dry-run", action="store_true", help="Sinh nhanh dữ liệu mẫu không cần API key")
    parser.add_argument("--provider", default="gemini", choices=["gemini"], help="Teacher API provider")
    parser.add_argument("--model", default="gemini-2.5-flash", help="Teacher model")
    parser.add_argument("--count", type=int, default=40, help="Số mẫu cần sinh thêm mỗi tác vụ")
    parser.add_argument("--out", default="ai-distillation/data", help="Thư mục xuất train.jsonl & eval.jsonl")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    rows = [to_chatml(ex) for ex in SEED_EXAMPLES]

    if not args.dry_run:
        api_key = os.environ.get("GEMINI_API_KEY") or os.environ.get("GOOGLE_API_KEY")
        if not api_key:
            raise SystemExit("Thiếu GEMINI_API_KEY hoặc GOOGLE_API_KEY (hoặc dùng --dry-run).")
        levels = ["BELOW_A1", "A1", "A2", "B1", "B2"]
        words = ["collaborate", "hesitate", "curriculum", "proficiency", "consistent", "flexible"]
        for i in range(args.count):
            lvl = random.choice(levels)
            hrs = random.choice([3, 4, 5, 6, 8, 10])
            u_plan = (
                f"Kết quả test đầu vào:\n- Trình độ hiện tại: {lvl}\n"
                f"- Mức từ vựng CEFR-J: {lvl}\n- Chủ đề yếu: Mệnh đề quan hệ, Từ nối\n"
                f"- Từ chưa biết: {', '.join(random.sample(words, 3))}\n"
                f"- Thời gian học mỗi tuần: {hrs} giờ."
            )
            ans_plan = call_gemini(api_key, args.model, SYSTEM_PLAN, u_plan)
            rows.append(to_chatml({"task": "plan", "system": SYSTEM_PLAN, "user": u_plan, "assistant": ans_plan}))

            w = words[i % len(words)]
            u_vocab = f'Giải thích từ tiếng Anh: "{w}" (mức CEFR-J hệ thống: B1, trình độ người học: {lvl}).'
            ans_vocab = call_gemini(api_key, args.model, SYSTEM_VOCAB, u_vocab)
            rows.append(to_chatml({"task": "vocab", "system": SYSTEM_VOCAB, "user": u_vocab, "assistant": ans_vocab}))

    random.Random(42).shuffle(rows)
    split = max(1, int(len(rows) * 0.85))
    train_rows = rows[:split]
    eval_rows = rows[split:] or rows[:1]

    (out_dir / "train.jsonl").write_text(
        "\n".join(json.dumps(r, ensure_ascii=False) for r in train_rows) + "\n", encoding="utf-8"
    )
    (out_dir / "eval.jsonl").write_text(
        "\n".join(json.dumps(r, ensure_ascii=False) for r in eval_rows) + "\n", encoding="utf-8"
    )
    print(f"Wrote {len(train_rows)} train and {len(eval_rows)} eval samples to {out_dir}")


if __name__ == "__main__":
    main()
