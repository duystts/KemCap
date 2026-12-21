# %% [markdown]
# # Fine-tune & Chưng cất Student Model (Qwen2.5-1.5B-Instruct) bằng Unsloth QLoRA
# Chạy trên Google Colab (GPU T4 16GB free) hoặc Kaggle T4.
# Kết quả xuất ra file GGUF Q4_K_M (~1.0 GB) để chạy mượt trên máy 8 GB RAM qua Ollama.

# %% Cài đặt thư viện (bỏ comment khi chạy trên Colab)
# !pip install -q "unsloth[colab-new] @ git+https://github.com/unslothai/unsloth.git"
# !pip install -q --no-deps trl peft accelerate bitsandbytes datasets

# %% Nạp Student Model (4-bit)
from datasets import load_dataset
from transformers import TrainingArguments
from trl import SFTTrainer
from unsloth import FastLanguageModel
from unsloth.chat_templates import get_chat_template

MAX_SEQ_LENGTH = 2048
BASE_MODEL = "unsloth/Qwen2.5-1.5B-Instruct-bnb-4bit"  # hoặc Qwen2.5-3B-Instruct-bnb-4bit

model, tokenizer = FastLanguageModel.from_pretrained(
    model_name=BASE_MODEL,
    max_seq_length=MAX_SEQ_LENGTH,
    dtype=None,
    load_in_4bit=True,
)
tokenizer = get_chat_template(tokenizer, chat_template="qwen-2.5")

model = FastLanguageModel.get_peft_model(
    model,
    r=16,
    target_modules=["q_proj", "k_proj", "v_proj", "o_proj", "gate_proj", "up_proj", "down_proj"],
    lora_alpha=16,
    lora_dropout=0,
    bias="none",
    use_gradient_checkpointing="unsloth",
    random_state=42,
)

# %% Chuẩn bị dữ liệu ChatML từ train.jsonl
dataset = load_dataset("json", data_files={"train": "data/train.jsonl"}, split="train")


def format_prompts(examples):
    texts = [
        tokenizer.apply_chat_template(msgs, tokenize=False, add_generation_prompt=False)
        for msgs in examples["messages"]
    ]
    return {"text": texts}


dataset = dataset.map(format_prompts, batched=True)

# %% Huấn luyện QLoRA
trainer = SFTTrainer(
    model=model,
    tokenizer=tokenizer,
    train_dataset=dataset,
    dataset_text_field="text",
    max_seq_length=MAX_SEQ_LENGTH,
    dataset_num_proc=2,
    args=TrainingArguments(
        per_device_train_batch_size=2,
        gradient_accumulation_steps=4,
        warmup_steps=10,
        num_train_epochs=3,
        learning_rate=2e-4,
        fp16=True,
        logging_steps=10,
        optim="adamw_8bit",
        weight_decay=0.01,
        lr_scheduler_type="cosine",
        seed=42,
        output_dir="outputs",
    ),
)
trainer.train()

# %% Xuất sang GGUF Q4_K_M để nạp vào Ollama
model.save_pretrained_gguf(
    "english-platform-tutor",
    tokenizer,
    quantization_method="q4_k_m",
)
print("Đã xuất file GGUF xong! Tải về máy và chạy: ollama create english-tutor -f Modelfile")
