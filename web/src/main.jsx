import React, { useState, useEffect } from "react";
import { createRoot } from "react-dom/client";
import {
  ArrowRightLeft,
  Plus,
  MapPin,
  Search,
  Bell,
  LogOut,
  X,
  ChartNoAxesColumn,
  UserRound,
  Clock3,
  ChevronRight,
  RefreshCw,
} from "lucide-react";
import { api, foods, labels } from "./data";
import s from "./styles/App.module.css";

import { Area, Fruit, Dialog } from "./Shared";
import { Publish, Login } from "./Forms";
import { Deal } from "./Deal";
import { Monitor } from "./Monitor";

function App() {
  const [page, go] = useState("Лента"),
    [account, setAccount] = useState(null),
    [feed, setFeed] = useState([]),
    [stats, setStats] = useState();
  const [q, search] = useState(""),
    [area, filter] = useState(""),
    [modal, show] = useState(null),
    [error, fail] = useState(""),
    [busy, wait] = useState(false),
    [loading, load] = useState(true);
  const [revision, refresh] = useState(0),
    [more, setMore] = useState(false);
  const user = account?.user;
  const reload = () => refresh((r) => r + 1);
  useEffect(() => {
    let alive = true;
    const update = async () => {
      try {
        const auth = sessionStorage.getItem("token");
        if (auth) {
          const profile = await api("/me");
          if (alive) setAccount(profile);
          if (page === "Статистика") {
            const report = await api("/stats");
            if (alive) setStats(report);
          }
        }
      } catch (e) {
        if (alive) fail(e.message);
      }
    };
    update();
    const timer = setInterval(update, 5000);
    return () => {
      alive = false;
      clearInterval(timer);
    };
  }, [revision, page]);
  const query = (before) =>
    "/listings?" +
    new URLSearchParams({ q, district: area, ...(before ? { before } : {}) });
  useEffect(() => {
    let alive = true;
    const timer = setTimeout(async () => {
      try {
        const data = await api(query());
        if (alive) {
          setFeed(data);
          setMore(data.length === 24);
        }
      } catch (e) {
        if (alive) fail(e.message);
      } finally {
        if (alive) load(false);
      }
    }, 180);
    return () => {
      alive = false;
      clearTimeout(timer);
    };
  }, [q, area, revision, page]);
  const open = (m) => {
    fail("");
    show(m);
  };
  const visit = (p) => {
    if (!user && p !== "Лента") return open("login");
    go(p);
    open(null);
    reload();
  };
  const run = async (fn) => {
    if (busy) return;
    wait(true);
    fail("");
    try {
      await fn();
      show(null);
      reload();
    } catch (e) {
      fail(e.message);
    } finally {
      wait(false);
    }
  };
  const submit = (fn) => (e) => {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.currentTarget));
    run(() => fn(data));
  };
  const signIn = async (data, reg = false) => {
    const auth = await api(reg ? "/register" : "/login", data);
    sessionStorage.setItem("token", auth.token);
    setAccount(await api("/me"));
  };
  const add = () => open(user ? "new" : "login");
  const available =
    account?.items.filter(
      (x) => x.status === "OPEN" && x.expires_on >= account.today,
    ) || [];
  const item = typeof modal === "object" ? modal : null;
  const message = error && (
    <div role="alert" className={s.alert}>
      {error}
      <button onClick={() => fail("")} aria-label="Скрыть">
        <X size={16} />
      </button>
    </div>
  );
  return (
    <div className={s.app} aria-busy={busy}>
      <header>
        <div className={s.bar}>
          <button className={s.brand} onClick={() => visit("Лента")}>
            <span>
              <ArrowRightLeft />
            </span>
            FoodSwap
          </button>
          <nav>
            {["Лента", "Мои продукты", "Обмены"].map((p) => (
              <button
                key={p}
                aria-current={page === p}
                onClick={() => visit(p)}
              >
                {p}
              </button>
            ))}
          </nav>
          <div className={s.row}>
            {user ? (
              <>
                <button
                  title="Статистика"
                  aria-label="Статистика"
                  onClick={() => visit("Статистика")}
                >
                  <ChartNoAxesColumn />
                </button>
                <button aria-label="Уведомления" onClick={() => open("bell")}>
                  <Bell />
                </button>
                <button
                  className={s.avatar}
                  title={user.name}
                  aria-label="Профиль"
                  onClick={() => open("profile")}
                >
                  {user.name[0]}
                </button>
              </>
            ) : (
              <button onClick={() => open("login")}>
                <UserRound size={18} />
                Войти
              </button>
            )}
            <button
              className={s.green}
              onClick={add}
              aria-label="Добавить продукт"
            >
              <Plus size={19} />
              <span>Добавить</span>
            </button>
          </div>
        </div>
      </header>
      <main>
        {!modal && message}
        {page === "Лента" && (
          <>
            <section className={s.hero}>
              <div>
                <div className={s.loc}>
                  <MapPin size={15} />
                  Алматы
                </div>
                <h1>
                  Обмен продуктами
                  <br />
                  по соседству
                </h1>
                <p>Предложите своё и найдите то, что нужно вам.</p>
              </div>
              <div className={s.art}>
                <Fruit icon="avocado" />
                <Fruit icon="bread" />
                <Fruit icon="tomato" />
                <span>
                  <ArrowRightLeft />
                </span>
              </div>
            </section>
            <div className={s.tools}>
              <h2>Рядом с вами</h2>
              <div>
                <label className={s.search}>
                  <Search size={20} />
                  <input
                    value={q}
                    placeholder="Найти продукт"
                    aria-label="Поиск"
                    onChange={(e) => search(e.target.value)}
                  />
                </label>
                <Area
                  all
                  value={area}
                  onChange={(e) => filter(e.target.value)}
                />
                <button onClick={reload} aria-label="Обновить">
                  <RefreshCw size={17} />
                </button>
              </div>
            </div>
          </>
        )}
        {page !== "Лента" && (
          <div className={s.tools}>
            <h2>{page}</h2>
            <button onClick={reload}>
              <RefreshCw size={17} />
              Обновить
            </button>
          </div>
        )}
        {page === "Статистика" && <Monitor stats={stats} />}
        {page === "Обмены" && (
          <div className={s.deals}>
            {account?.swaps.length === 0 && (
              <p>Здесь появятся входящие и отправленные предложения.</p>
            )}
            {account?.swaps.map((d) => (
              <Deal
                key={d.id}
                deal={d}
                id={user.id}
                act={(id, a) => run(() => api("/swaps/" + id + "/" + a, {}))}
              />
            ))}
          </div>
        )}
        {["Лента", "Мои продукты"].includes(page) && (
          <>
            <div className={s.grid}>
              {(page === "Лента" ? feed : account?.items || []).map((x) => {
                const mine = x.owner_id === user?.id;
                return (
                  <article className={s.card} key={x.id}>
                    <div
                      className={s.image}
                      style={{ backgroundColor: foods[x.icon][1] }}
                    >
                      <Fruit icon={x.icon} />
                      <span>{x.amount}</span>
                    </div>
                    <div className={s.body}>
                      <small>
                        <MapPin size={14} />
                        {x.district}
                      </small>
                      <h3>{x.title}</h3>
                      <p>
                        <ArrowRightLeft size={16} />
                        {x.desired}
                      </p>
                      <div className={s.between}>
                        <small>
                          <Clock3 size={14} />
                          до {x.expires_on.split("-").reverse().join(".")}
                        </small>
                      </div>
                      {mine ? (
                        <div className={s.between}>
                          <span className={s.tag}>
                            {["REMOVED", "OPEN"].includes(x.status) &&
                            x.expires_on < account.today
                              ? "Срок истёк"
                              : x.status === "OPEN"
                                ? "Ваш продукт"
                                : labels[x.status]}
                          </span>
                          {x.status === "OPEN" && (
                            <button onClick={() => open({ remove: x.id })}>
                              Снять
                            </button>
                          )}
                        </div>
                      ) : (
                        <button
                          className={s.soft}
                          onClick={() => open(user ? x : "login")}
                        >
                          Предложить обмен
                          <ChevronRight size={16} />
                        </button>
                      )}
                    </div>
                  </article>
                );
              })}
            </div>
            {!loading &&
              !(page === "Лента" ? feed : account?.items)?.length && (
                <p>
                  {page === "Лента"
                    ? "Ничего не нашли. Попробуйте другой район или название."
                    : "Добавьте свой первый продукт для обмена."}
                </p>
              )}
            {loading && <p>Загружаем объявления…</p>}
            {page === "Лента" && more && (
              <button
                className={s.more}
                onClick={async () => {
                  try {
                    const next = await api(query(feed.at(-1).id));
                    setFeed([...feed, ...next]);
                    setMore(next.length === 24);
                  } catch (e) {
                    fail(e.message);
                  }
                }}
              >
                Показать ещё
              </button>
            )}
          </>
        )}
      </main>
      {modal && (
        <Dialog close={() => open(null)}>
          {modal === "login" && (
            <Login
              submit={(e, reg) => submit((data) => signIn(data, reg))(e)}
              quick={(name) =>
                run(() =>
                  signIn({ email: name + "@demo.kz", password: "foodswap123" }),
                )
              }
            />
          )}
          {modal === "new" && (
            <Publish
              account={account}
              submit={submit(async (data) => {
                await api("/listings", data);
                go("Мои продукты");
              })}
            />
          )}
          {item?.remove && (
            <>
              <h2>Снять объявление?</h2>
              <p>Связанные предложения будут отклонены.</p>
              <button
                className={s.green}
                onClick={() =>
                  run(() => api("/listings/" + item.remove, null, "DELETE"))
                }
              >
                Снять с публикации
              </button>
            </>
          )}
          {item?.title && (
            <form
              onSubmit={submit(async (data) => {
                await api("/swaps", {
                  ...data,
                  wanted: item.id,
                  offered: Number(data.offered),
                });
                go("Обмены");
              })}
            >
              <h2>Предложить обмен</h2>
              <div className={s.pair}>
                <Fruit icon={item.icon} />
                <b>
                  {item.title} · {item.amount}
                </b>
              </div>
              <p>
                {item.name} · {item.district}
                <br />
                Взамен хочет {item.desired.toLowerCase()}
              </p>
              {available.length ? (
                <>
                  <label>
                    Ваш продукт
                    <select name="offered">
                      {available.map((x) => (
                        <option key={x.id} value={x.id}>
                          {x.title} · {x.amount}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Сообщение
                    <textarea
                      name="note"
                      rows={3}
                      placeholder="Предложите время и место встречи"
                      maxLength={250}
                    />
                  </label>
                  <button className={s.green}>Отправить предложение</button>
                </>
              ) : (
                <button type="button" className={s.green} onClick={add}>
                  Сначала добавьте свой продукт
                </button>
              )}
            </form>
          )}
          {modal === "profile" && (
            <>
              <h2>{user.name}</h2>
              <p>
                {user.email} · {user.district}
              </p>
              <button
                className={s.soft}
                onClick={() =>
                  run(async () => {
                    await api("/logout", {});
                    sessionStorage.removeItem("token");
                    go("Лента");
                    setAccount(null);
                  })
                }
              >
                <LogOut size={18} />
                Выйти
              </button>
            </>
          )}
          {modal === "bell" && (
            <>
              <h2>Уведомления</h2>
              {account.notifications.length === 0 && (
                <p>Уведомлений пока нет.</p>
              )}
              {account.notifications.map((n) => (
                <button
                  className={s.notice}
                  key={n.id}
                  onClick={() => visit("Обмены")}
                >
                  #{n.swap_id} · {labels[n.kind]}
                </button>
              ))}
            </>
          )}
          {message}
        </Dialog>
      )}
    </div>
  );
}
createRoot(document.getElementById("root")).render(<App />);
