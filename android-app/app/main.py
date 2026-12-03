import os
import sqlite3
from pathlib import Path
from contextlib import closing

import httpx
from dotenv import load_dotenv
import secrets

from fastapi import FastAPI, HTTPException, Header
from fastapi.staticfiles import StaticFiles
from fastapi.responses import FileResponse
from pydantic import BaseModel

BASE_DIR = Path(__file__).resolve().parent.parent
load_dotenv(BASE_DIR / ".env")

DB_PATH = BASE_DIR / os.getenv("DATABASE_PATH", "data/kmv_guest.db")
DB_PATH.parent.mkdir(parents=True, exist_ok=True)

APP_NAME = os.getenv("APP_NAME", "KMV Guest")
ADMIN_TOKEN = os.getenv("ADMIN_TOKEN", "").strip()
QWEN_API_KEY = os.getenv("QWEN_API_KEY", "").strip()
QWEN_MODEL = os.getenv("QWEN_MODEL", "qwen-plus")
QWEN_URL = os.getenv(
    "QWEN_BASE_URL",
    "https://dashscope.aliyuncs.com/compatible-mode/v1"
).rstrip("/") + "/chat/completions"

app = FastAPI(title=APP_NAME, version="0.1.0")

def connect():
    db = sqlite3.connect(DB_PATH)
    db.row_factory = sqlite3.Row
    return db

def init_db():
    with closing(connect()) as db:
        db.executescript("""
        CREATE TABLE IF NOT EXISTS places (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL,
            description TEXT NOT NULL,
            category TEXT NOT NULL,
            city TEXT NOT NULL
        );

        CREATE TABLE IF NOT EXISTS conversations (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS requests (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            title TEXT NOT NULL,
            type TEXT NOT NULL DEFAULT 'other',
            date TEXT DEFAULT '',
            people TEXT DEFAULT '',
            name TEXT NOT NULL,
            phone TEXT NOT NULL,
            comment TEXT DEFAULT '',
            city TEXT DEFAULT '',
            hotel TEXT DEFAULT '',
            status TEXT NOT NULL DEFAULT 'new',
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        );

        CREATE TABLE IF NOT EXISTS messages (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            conversation_id INTEGER NOT NULL,
            role TEXT NOT NULL,
            content TEXT NOT NULL,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY(conversation_id) REFERENCES conversations(id)
        );
        """)

        count = db.execute("SELECT COUNT(*) FROM places").fetchone()[0]
        if count == 0:
            places = [
                ("Гора Машук", "Знаменитая гора Пятигорска. Подходит для прогулок и панорамных видов.", "Природа", "Пятигорск"),
                ("Озеро Провал", "Известная природная достопримечательность с бирюзовой водой.", "Достопримечательность", "Пятигорск"),
                ("Парк Цветник", "Исторический парк в центре города для прогулок и отдыха.", "Парк", "Пятигорск"),
                ("Место дуэли Лермонтова", "Мемориальное место, связанное с последними днями Михаила Лермонтова.", "История", "Пятигорск"),
                ("Эолова арфа", "Историческая беседка с красивым видом на город и окрестности.", "Смотровая площадка", "Пятигорск"),
                ("Канатная дорога", "Подъём на гору Машук и возможность увидеть панораму Пятигорска.", "Развлечения", "Пятигорск"),
            ]
            db.executemany(
                "INSERT INTO places(name, description, category, city) VALUES (?, ?, ?, ?)",
                places
            )
        db.commit()

@app.on_event("startup")
def startup():
    init_db()

@app.get("/api/health")
def health():
    with closing(connect()) as db:
        db.execute("SELECT 1")
    return {
        "status": "ok",
        "service": APP_NAME,
        "version": "0.1.0",
        "database": True,
        "ai_configured": bool(QWEN_API_KEY)
    }

@app.get("/api/places")
def get_places(search: str = ""):
    with closing(connect()) as db:
        if search.strip():
            term = f"%{search.strip()}%"
            rows = db.execute(
                """SELECT * FROM places
                   WHERE name LIKE ? OR description LIKE ?
                   OR category LIKE ? OR city LIKE ? ORDER BY id""",
                (term, term, term, term)
            ).fetchall()
        else:
            rows = db.execute("SELECT * FROM places ORDER BY id").fetchall()
    return [dict(row) for row in rows]

class ChatRequest(BaseModel):
    message: str
    conversation_id: int | None = None
    context: str | None = None

class RequestIn(BaseModel):
    title: str
    type: str = "other"
    date: str = ""
    people: str = ""
    name: str
    phone: str
    comment: str = ""
    city: str = ""
    hotel: str = ""

class StatusIn(BaseModel):
    status: str

@app.post("/api/requests")
def create_request(r: RequestIn):
    if not r.name.strip() or not r.phone.strip():
        raise HTTPException(status_code=400, detail="Укажите имя и телефон")
    with closing(connect()) as db:
        cur = db.execute(
            """INSERT INTO requests(title, type, date, people, name, phone, comment, city, hotel)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            (r.title[:200], r.type[:30], r.date[:40], r.people[:10], r.name[:100],
             r.phone[:40], r.comment[:1000], r.city[:60], r.hotel[:120])
        )
        db.commit()
    return {"id": cur.lastrowid, "status": "new"}

def require_admin(token: str | None):
    if not ADMIN_TOKEN:
        raise HTTPException(status_code=503, detail="Задайте ADMIN_TOKEN в .env")
    if not token or not secrets.compare_digest(token, ADMIN_TOKEN):
        raise HTTPException(status_code=401, detail="Неверный пароль")

@app.get("/api/requests")
def list_requests(x_admin_token: str | None = Header(default=None)):
    require_admin(x_admin_token)
    with closing(connect()) as db:
        rows = db.execute("SELECT * FROM requests ORDER BY id DESC LIMIT 200").fetchall()
    return [dict(row) for row in rows]

@app.post("/api/requests/{request_id}/status")
def set_request_status(request_id: int, body: StatusIn, x_admin_token: str | None = Header(default=None)):
    require_admin(x_admin_token)
    if body.status not in ("new", "work", "done", "cancel"):
        raise HTTPException(status_code=400, detail="Неверный статус")
    with closing(connect()) as db:
        db.execute("UPDATE requests SET status = ? WHERE id = ?", (body.status, request_id))
        db.commit()
    return {"ok": True}

async def ask_qwen(history, context=None):
    if not QWEN_API_KEY:
        return (
            "AI-консьерж пока не подключён. Но я могу помочь с каталогом "
            "достопримечательностей. Добавь ключ Qwen в файл .env, чтобы "
            "включить полноценные ответы."
        )

    system_message = {
        "role": "system",
        "content": (
            "Ты дружелюбный туристический AI-консьерж проекта КМВ Гость. "
            "Помогаешь туристам путешествовать по Пятигорску и Кавказским "
            "Минеральным Водам. Отвечай на русском языке, понятно и полезно. "
            "Не выдумывай цены, расписания, наличие билетов и часы работы. "
            "Если не уверен, прямо скажи об этом. "
            "Отвечай коротко и без markdown-разметки. "
            "Опирайся только на справочник ниже, не добавляй от себя адреса, цены, "
            "часы работы и номера маршрутов. Если в справочнике ответа нет, "
            "предложи спросить на ресепшене."
            + (("\n\nСПРАВОЧНИК:\n" + context[:12000]) if context else "")
        )
    }

    async with httpx.AsyncClient(timeout=45) as client:
        response = await client.post(
            QWEN_URL,
            headers={
                "Authorization": f"Bearer {QWEN_API_KEY}",
                "Content-Type": "application/json"
            },
            json={
                "model": QWEN_MODEL,
                "messages": [system_message] + history,
                "temperature": 0.7
            }
        )

    if response.status_code >= 400:
        raise HTTPException(
            status_code=502,
            detail=f"Ошибка Qwen API: {response.text[:500]}"
        )

    data = response.json()
    return data["choices"][0]["message"]["content"]

@app.post("/api/chat")
async def chat(request: ChatRequest):
    message = request.message.strip()
    if not message:
        raise HTTPException(status_code=400, detail="Пустое сообщение")
    if len(message) > 4000:
        raise HTTPException(status_code=400, detail="Сообщение слишком длинное")

    with closing(connect()) as db:
        conversation_id = request.conversation_id

        if conversation_id is None:
            cursor = db.execute("INSERT INTO conversations DEFAULT VALUES")
            conversation_id = cursor.lastrowid
        else:
            exists = db.execute(
                "SELECT id FROM conversations WHERE id = ?",
                (conversation_id,)
            ).fetchone()
            if not exists:
                raise HTTPException(status_code=404, detail="Диалог не найден")

        db.execute(
            "INSERT INTO messages(conversation_id, role, content) VALUES (?, ?, ?)",
            (conversation_id, "user", message)
        )
        rows = db.execute(
            """SELECT role, content FROM messages
               WHERE conversation_id = ? ORDER BY id DESC LIMIT 20""",
            (conversation_id,)
        ).fetchall()
        db.commit()

    history = [dict(row) for row in reversed(rows)]

    try:
        answer = await ask_qwen(history, request.context)
    except httpx.HTTPError as exc:
        raise HTTPException(status_code=502, detail=f"Не удалось связаться с Qwen: {exc}")

    with closing(connect()) as db:
        db.execute(
            "INSERT INTO messages(conversation_id, role, content) VALUES (?, ?, ?)",
            (conversation_id, "assistant", answer)
        )
        db.commit()

    return {
        "conversation_id": conversation_id,
        "answer": answer,
        "ai_enabled": bool(QWEN_API_KEY)
    }

@app.get("/api/conversations/{conversation_id}")
def get_conversation(conversation_id: int):
    with closing(connect()) as db:
        rows = db.execute(
            """SELECT role, content, created_at FROM messages
               WHERE conversation_id = ? ORDER BY id""",
            (conversation_id,)
        ).fetchall()
    return [dict(row) for row in rows]

app.mount("/static", StaticFiles(directory=BASE_DIR / "app" / "static"), name="static")

@app.get("/admin")
def admin():
    return FileResponse(BASE_DIR / "app" / "static" / "admin.html")

@app.get("/")
def index():
    return FileResponse(BASE_DIR / "app" / "static" / "index.html")
