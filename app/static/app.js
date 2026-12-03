const placesList = document.getElementById("places-list");
const searchInput = document.getElementById("search");
const messages = document.getElementById("messages");
const chatForm = document.getElementById("chat-form");
const chatInput = document.getElementById("chat-input");
const chatStatus = document.getElementById("chat-status");

let conversationId = null;

async function loadPlaces(search = "") {
  try {
    const response = await fetch("/api/places?search=" + encodeURIComponent(search));
    if (!response.ok) throw new Error("Ошибка загрузки");
    const places = await response.json();

    placesList.replaceChildren();

    if (!places.length) {
      placesList.textContent = "Ничего не найдено.";
      return;
    }

    places.forEach(place => {
      const card = document.createElement("article");
      card.className = "place-card";

      const category = document.createElement("div");
      category.className = "category";
      category.textContent = place.category + " · " + place.city;

      const title = document.createElement("h3");
      title.textContent = place.name;

      const description = document.createElement("p");
      description.textContent = place.description;

      card.append(category, title, description);
      placesList.append(card);
    });
  } catch (error) {
    placesList.textContent = "Не удалось загрузить каталог. Проверь сервер.";
  }
}

searchInput.addEventListener("input", () => loadPlaces(searchInput.value));

function addMessage(text, role) {
  const item = document.createElement("div");
  item.className = "message " + role;
  item.textContent = text;
  messages.append(item);
  messages.scrollTop = messages.scrollHeight;
}

chatForm.addEventListener("submit", async event => {
  event.preventDefault();

  const message = chatInput.value.trim();
  if (!message) return;

  addMessage(message, "user");
  chatInput.value = "";
  chatInput.disabled = true;
  chatStatus.textContent = "Консьерж готовит ответ...";

  try {
    const response = await fetch("/api/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        message,
        conversation_id: conversationId
      })
    });

    const data = await response.json();
    if (!response.ok) {
      throw new Error(data.detail || "Ошибка сервера");
    }

    conversationId = data.conversation_id;
    addMessage(data.answer, "assistant");
    chatStatus.textContent = data.ai_enabled
      ? "AI-консьерж подключён"
      : "Демонстрационный режим: добавь ключ Qwen в .env";
  } catch (error) {
    addMessage("Не удалось получить ответ: " + error.message, "assistant");
    chatStatus.textContent = "Проверь подключение к серверу";
  } finally {
    chatInput.disabled = false;
    chatInput.focus();
  }
});

loadPlaces();
