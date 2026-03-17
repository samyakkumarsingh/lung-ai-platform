from pathlib import Path
import shutil
import uuid
import logging

import cv2
import numpy as np
from fastapi import FastAPI, File, HTTPException, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles
from ultralytics import YOLO


logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("ai-engine")

BASE_DIR = Path(__file__).resolve().parent
MODEL_PATH = BASE_DIR / "model" / "best.pt"
UPLOAD_FOLDER = BASE_DIR / "uploads"
RESULT_FOLDER = BASE_DIR / "results"

UPLOAD_FOLDER.mkdir(parents=True, exist_ok=True)
RESULT_FOLDER.mkdir(parents=True, exist_ok=True)

app = FastAPI(title="Lung AI Detection Engine", version="1.0.0")

# Allow all origins in development — the Spring Boot backend proxies heatmap URLs
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.mount("/results", StaticFiles(directory=str(RESULT_FOLDER)), name="results")

# Load YOLO model once at startup.
logger.info("Loading YOLO model from %s", MODEL_PATH)
model = YOLO(str(MODEL_PATH))
logger.info("YOLO model loaded successfully.")


@app.get("/")
def home():
    return {"message": "AI Engine Running", "status": "ok"}


@app.get("/health")
def health():
    """Health check endpoint for readiness probes."""
    return {"status": "ok", "model_loaded": True}


@app.post("/predict")
async def predict(file: UploadFile = File(...)):
    safe_name = Path(file.filename or "uploaded-scan").name
    upload_path = UPLOAD_FOLDER / f"{uuid.uuid4().hex}_{safe_name}"
    logger.info("Received scan '%s', saving to %s", safe_name, upload_path)

    with upload_path.open("wb") as buffer:
        shutil.copyfileobj(file.file, buffer)

    try:
        results = model(str(upload_path))
        detections = build_detections(results)
        prediction, confidence = summarize_prediction(detections)
        heatmap_path = generate_heatmap(upload_path, detections)

        logger.info(
            "Prediction for '%s': %s (%.4f), %d detections, heatmap=%s",
            safe_name, prediction, confidence, len(detections), heatmap_path,
        )

        return {
            "filename": safe_name,
            "prediction": prediction,
            "confidence": confidence,
            "heatmap": heatmap_path,
            "detections": detections,
        }
    except Exception as exc:
        logger.exception("Prediction failed for '%s'", safe_name)
        raise HTTPException(status_code=500, detail=f"Prediction failed: {exc}") from exc


def build_detections(results):
    detections = []

    for result in results:
        for box in result.boxes:
            x1, y1, x2, y2 = box.xyxy[0].tolist()
            confidence = float(box.conf[0])
            class_index = int(box.cls[0])

            detections.append(
                {
                    "class": model.names[class_index],
                    "confidence": round(confidence, 5),
                    "bbox": [round(x1, 3), round(y1, 3), round(x2, 3), round(y2, 3)],
                }
            )

    return detections


def summarize_prediction(detections):
    if not detections:
        return "NO_FINDING", 0.0

    top_detection = max(detections, key=lambda detection: detection["confidence"])
    return top_detection["class"], round(float(top_detection["confidence"]), 5)


def generate_heatmap(image_path: Path, detections):
    image = cv2.imread(str(image_path))
    if image is None:
        logger.warning("Could not read image at %s for heatmap generation", image_path)
        return None

    height, width = image.shape[:2]
    attention_map = np.zeros((height, width), dtype=np.float32)

    for detection in detections:
        x1, y1, x2, y2 = clamp_bbox(detection["bbox"], width, height)
        if x2 <= x1 or y2 <= y1:
            continue

        region = np.zeros((height, width), dtype=np.float32)
        region[y1:y2, x1:x2] = max(float(detection["confidence"]), 0.15)

        sigma_x = max((x2 - x1) / 3.0, 1.0)
        sigma_y = max((y2 - y1) / 3.0, 1.0)
        region = cv2.GaussianBlur(region, (0, 0), sigmaX=sigma_x, sigmaY=sigma_y)
        attention_map = np.maximum(attention_map, region)

    if float(attention_map.max()) == 0.0:
        attention_map = np.full((height, width), 0.08, dtype=np.float32)

    attention_map = attention_map / float(attention_map.max())
    heatmap = np.uint8(attention_map * 255)
    colored_heatmap = cv2.applyColorMap(heatmap, cv2.COLORMAP_JET)
    blended = cv2.addWeighted(image, 0.62, colored_heatmap, 0.38, 0.0)

    heatmap_name = f"{image_path.stem}_heatmap.jpg"
    heatmap_path = RESULT_FOLDER / heatmap_name
    cv2.imwrite(str(heatmap_path), blended)
    logger.info("Heatmap saved to %s", heatmap_path)

    return f"/results/{heatmap_name}"


def clamp_bbox(bbox, image_width, image_height):
    x1, y1, x2, y2 = bbox
    return (
        max(0, min(int(x1), image_width - 1)),
        max(0, min(int(y1), image_height - 1)),
        max(0, min(int(x2), image_width)),
        max(0, min(int(y2), image_height)),
    )
