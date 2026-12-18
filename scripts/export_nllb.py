# language: Python 3.10+, file: scripts/export_nllb.py
# pip install "optimum[onnxruntime]" transformers sentencepiece huggingface_hub onnx onnxruntime
# اجرا در Google Colab یا لوکال: python scripts/export_nllb.py
# خروجی: dist/nllb-int8.zip  ← این فایل را در Release با تگ models-v1 آپلود کنید
import json
import shutil
import zipfile
from pathlib import Path

from huggingface_hub import hf_hub_download
from onnxruntime.quantization import QuantType, quantize_dynamic
from optimum.onnxruntime import ORTModelForSeq2SeqLM
from transformers import AutoTokenizer

MODEL = "facebook/nllb-200-distilled-600M"
OUT = Path("dist/nllb")
FP32 = OUT / "fp32"
ZIP_PATH = Path("dist/nllb-int8.zip")

LANG_CODES = [
    "eng_Latn", "pes_Arab", "arb_Arab", "fra_Latn",
    "deu_Latn", "spa_Latn", "tur_Latn", "rus_Cyrl",
]

OUT.mkdir(parents=True, exist_ok=True)

print("1/4 تبدیل به ONNX")
model = ORTModelForSeq2SeqLM.from_pretrained(MODEL, export=True)
model.save_pretrained(FP32)

print("2/4 کوانتیزه‌سازی int8")
for name in ["encoder_model.onnx", "decoder_model.onnx"]:
    quantize_dynamic(
        model_input=str(FP32 / name),
        model_output=str(OUT / name),
        weight_type=QuantType.QInt8,
    )

print("3/4 توکنایزر و شناسه‌ی زبان‌ها")
tok = AutoTokenizer.from_pretrained(MODEL)
lang_ids = {}
for code in LANG_CODES:
    tid = tok.convert_tokens_to_ids(code)
    if tid == tok.unk_token_id:
        raise RuntimeError(f"کد زبان پیدا نشد: {code}")
    lang_ids[code] = tid
(OUT / "lang_ids.json").write_text(json.dumps(lang_ids, indent=2), encoding="utf-8")

spm_src = hf_hub_download(repo_id=MODEL, filename="sentencepiece.bpe.model")
shutil.copy(spm_src, OUT / "sentencepiece.bpe.model")

print("4/4 ساخت zip")
FILES = ["encoder_model.onnx", "decoder_model.onnx", "sentencepiece.bpe.model", "lang_ids.json"]
ZIP_PATH.parent.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(ZIP_PATH, "w", compression=zipfile.ZIP_DEFLATED) as z:
    for f in FILES:
        z.write(OUT / f, arcname=f)

print("Done:", ZIP_PATH, round(ZIP_PATH.stat().st_size / 1e6), "MB")
