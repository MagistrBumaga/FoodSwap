import React, { useRef, useEffect } from "react";
import { X } from "lucide-react";
import { districts } from "./data";
import s from "./styles/App.module.css";
export function Area({ value, onChange, all = false }) {
  return (
    <select
      aria-label="Район"
      name="district"
      value={value}
      onChange={onChange}
    >
      {all && <option value="">Все районы</option>}
      {districts.map((d) => (
        <option key={d}>{d}</option>
      ))}
    </select>
  );
}
export function Fruit({ icon }) {
  return <img alt="" src={"/food/" + icon + ".png"} />;
}
export function Dialog({ close, children }) {
  const ref = useRef();
  useEffect(() => {
    ref.current.showModal();
  }, []);
  return (
    <dialog
      ref={ref}
      onCancel={close}
      onClick={(e) => {
        if (e.target === ref.current) close();
      }}
    >
      <div className={s.dialog}>
        <button className={s.close} aria-label="Закрыть" onClick={close}>
          <X />
        </button>
        {children}
      </div>
    </dialog>
  );
}
