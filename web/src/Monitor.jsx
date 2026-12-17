import React from "react";
import s from "./styles/App.module.css";
export function Monitor({ stats }) {
  if (!stats) return <p>Загрузка статистики…</p>;
  return (
    <>
      <div className={s.metrics}>
        {[
          ["Обменов завершено", stats.completed],
          ["Событий создано", stats.events],
          ["Ждут отправки", stats.backlog],
          ["Обработано", stats.consumed],
        ].map(([k, v]) => (
          <article key={k}>
            <small>{k}</small>
            <h2>{v}</h2>
          </article>
        ))}
      </div>
      <article className={s.deal}>
        <h3>История событий · PostgreSQL</h3>
        {stats.offline ? (
          <p>Реплика недоступна. Обмены продолжают работать.</p>
        ) : (
          <>
            <p>
              {stats.report.replica
                ? "Чтение с реплики"
                : "Чтение с основной БД"}{" "}
              · {stats.report.total} записей
            </p>
            {[0, 1, 2, 3].map((i) => {
              let n =
                stats.partitions.find((p) => p.name === "history_" + i)?.n || 0;
              return (
                <div className={s.row} key={i}>
                  history_{i}
                  <progress value={n} max={stats.report.total || 1} />
                  {n}
                </div>
              );
            })}
          </>
        )}
      </article>
    </>
  );
}
