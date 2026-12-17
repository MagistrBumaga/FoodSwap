import React from "react";
import { ArrowRightLeft } from "lucide-react";
import { Fruit } from "./Shared";
import { labels } from "./data";
import s from "./styles/App.module.css";
export function Deal({ deal: d, id, act }) {
  const incoming = d.recipient === id;
  const done = incoming ? d.owner_done : d.sender_done;
  return (
    <article className={s.deal}>
      <div className={s.between}>
        <small>
          #{d.id} ·{" "}
          {incoming ? "От " + d.sender_name : "Кому — " + d.recipient_name}
        </small>
        <span className={s.tag}>{labels[d.state]}</span>
      </div>
      <div className={s.pair}>
        <Fruit icon={d.gift_icon} />
        <b>{d.gift}</b>
        <ArrowRightLeft />
        <Fruit icon={d.target_icon} />
        <b>{d.target}</b>
      </div>
      {d.note && <p>{d.note}</p>}
      {d.state === "ACCEPTED" && (
        <p>
          {done
            ? "Ждём подтверждения второго участника."
            : d.owner_done || d.sender_done
              ? "Второй участник уже подтвердил получение. Подтвердите свою часть."
              : "Подтвердите получение после встречи."}
        </p>
      )}
      <div className={s.row}>
        {(d.state === "PENDING"
          ? incoming
            ? ["accept", "decline"]
            : ["cancel"]
          : d.state === "ACCEPTED"
            ? done
              ? ["cancel"]
              : ["confirm", "cancel"]
            : []
        ).map((a) => (
          <button
            key={a}
            className={["accept", "confirm"].includes(a) ? s.green : s.soft}
            onClick={() => act(d.id, a)}
          >
            {labels[a]}
          </button>
        ))}
      </div>
    </article>
  );
}
