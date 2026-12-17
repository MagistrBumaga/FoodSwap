import React, { useState } from "react";
import { Area, Fruit } from "./Shared";
import { foods, districts } from "./data";
import s from "./styles/App.module.css";
export function Publish({ submit, account }) {
  const [icon, choose] = useState("apple");
  return (
    <form onSubmit={submit}>
      <h2>Добавить продукт</h2>
      <label>
        Название
        <input
          name="title"
          maxLength="80"
          placeholder="Например, зелёные яблоки"
          required
        />
      </label>
      <div className={s.icons}>
        {Object.keys(foods).map((i) => (
          <button
            type="button"
            key={i}
            title={foods[i][0]}
            aria-label={foods[i][0]}
            aria-pressed={icon === i}
            onClick={() => choose(i)}
          >
            <Fruit icon={i} />
          </button>
        ))}
      </div>
      <input type="hidden" name="icon" value={icon} />
      <div className={s.split}>
        <label>
          Количество
          <input name="amount" placeholder="1 кг" maxLength="40" required />
        </label>
        <label>
          Годен до
          <input name="expiresOn" type="date" min={account.today} required />
        </label>
      </div>
      <label>
        Что хотите взамен?
        <input
          name="desired"
          maxLength="120"
          placeholder="Мёд, овощи или другой вариант"
          required
        />
      </label>
      <label>
        Район встречи
        <select name="district" defaultValue={account.user.district}>
          {districts.map((d) => (
            <option key={d}>{d}</option>
          ))}
        </select>
      </label>
      <button className={s.green}>Опубликовать</button>
    </form>
  );
}
export function Login({ submit, quick }) {
  const [reg, setReg] = useState(false);
  return (
    <form onSubmit={(e) => submit(e, reg)}>
      <h2>{reg ? "Регистрация" : "Войти в FoodSwap"}</h2>
      {reg && (
        <>
          <label>
            Имя
            <input required maxLength="50" name="name" />
          </label>
          <label>
            Район
            <Area />
          </label>
        </>
      )}
      <label>
        Email
        <input name="email" type="email" required maxLength="150" />
      </label>
      <label>
        Пароль
        <input
          name="password"
          placeholder="От 8 символов"
          minLength="8"
          type="password"
          required
        />
      </label>
      <button className={s.green}>{reg ? "Создать аккаунт" : "Войти"}</button>
      <button type="button" onClick={() => setReg(!reg)}>
        {reg ? "Уже есть аккаунт" : "Зарегистрироваться"}
      </button>
      {!reg && (
        <>
          <small>Демо-вход для защиты</small>
          <div className={s.row}>
            {["Айдана", "Тимур", "Дана"].map((n, i) => (
              <button
                className={s.soft}
                type="button"
                key={n}
                onClick={() => quick(["aida", "timur", "dana"][i])}
              >
                {n}
              </button>
            ))}
          </div>
        </>
      )}
    </form>
  );
}
