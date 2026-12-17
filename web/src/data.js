export const districts = [
  "Бостандыкский",
  "Алмалинский",
  "Ауэзовский",
  "Медеуский",
  "Алатауский",
  "Жетысуский",
  "Наурызбайский",
  "Турксибский",
];
export const foods = {
  apple: ["Яблоко", "#ffebe1"],
  tomato: ["Помидор", "#fbe4db"],
  bread: ["Хлеб", "#fff0cd"],
  honey: ["Мёд", "#ffedc2"],
  carrot: ["Морковь", "#feeedb"],
  banana: ["Банан", "#fff4ce"],
  broccoli: ["Брокколи", "#dbf1e2"],
  avocado: ["Авокадо", "#e5f0cf"],
  rice: ["Крупа", "#e2ecf9"],
  cheese: ["Сыр", "#fff2ca"],
  milk: ["Молоко", "#e3ecf9"],
  potato: ["Картофель", "#f2e6d5"],
  cucumber: ["Огурец", "#d9f1df"],
  orange: ["Апельсин", "#ffecd6"],
  pear: ["Груша", "#eef3d3"],
  berry: ["Ягоды", "#fae0e6"],
  other: ["Другое", "#e8e5f5"],
};
export const labels = {
  OPEN: "Доступно",
  RESERVED: "В резерве",
  SWAPPED: "Обменяно",
  REMOVED: "Снято",
  EXPIRED: "Срок истёк",
  PENDING: "На рассмотрении",
  ACCEPTED: "В резерве",
  DECLINED: "Отклонено",
  CANCELLED: "Отменено",
  COMPLETED: "Завершено",
  Proposed: "Новое предложение",
  Accepted: "Предложение принято",
  Declined: "Предложение отклонено",
  Confirmed: "Один участник подтвердил передачу",
  Completed: "Обмен завершён",
  Cancelled: "Обмен отменён",
  accept: "Принять",
  decline: "Отклонить",
  cancel: "Отменить",
  confirm: "Я получил продукт",
};
export async function api(path, body, method = body ? "POST" : "GET") {
  const token = sessionStorage.getItem("token");
  const res = await fetch("/api" + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: "Bearer " + token } : {}),
    },
    body: body && JSON.stringify(body),
  });
  const text = await res.text();
  let data;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {}
  if (!res.ok) {
    if (res.status === 401 && token) {
      sessionStorage.removeItem("token");
      location.reload();
    }
    throw Error(
      data?.error || "Сервис недоступен. Проверьте данные и повторите попытку.",
    );
  }
  return data;
}
