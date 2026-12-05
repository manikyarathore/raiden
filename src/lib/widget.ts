import { registerPlugin } from "@capacitor/core";
import { native, type Item, type Role } from "./api";
import { at } from "./time";

/** feeds the home-screen widget (Android) with the coming week */
const Bridge = registerPlugin<{ setSchedule(o: { json: string }): Promise<void> }>("WidgetBridge");
const STOP = new Set(["and", "of", "the", "in", "for", "to", "with", "a", "an", "on", "&"]);

/** "Design and Analysis of Algorithms" → "DAA", "Compiler Design" → "CD", "Statistics" → "STAT" */
export function shortForm(course: string) {
  const words = course.replace(/\(.*?\)/g, " ").split(/[\s,:/&+-]+/).filter((w) => w && !STOP.has(w.toLowerCase()));
  if (!words.length) return course.slice(0, 4).toUpperCase();
  if (words.length === 1) return words[0].slice(0, 4).toUpperCase();
  return words.map((w) => (/^[IVX]+$/.test(w) ? " " + w : w[0].toUpperCase())).join("").trim().slice(0, 8);
}

/** "E.CR.404" → "404", "E.CL.705" → "705" */
export const roomShort = (room: string | null) => (room ? (room.match(/(\d+[A-Z]?)\D*$/)?.[1] || room.replace(/^E\./, "")) : "");

export async function pushWidget(items: Item[], role: Role) {
  if (!native) return;
  const forFaculty = role === "faculty";
  const data = {
    role,
    items: items.filter((i) => i.status !== "cancelled").map((i) => ({
      c: i.course, s: shortForm(i.course), r: i.room || "", rs: roomShort(i.room), f: i.floor || "",
      k: i.kind_word, x: i.status, st: at(i.date, i.start).getTime(), en: at(i.date, i.end).getTime(),
      w: forFaculty ? (i.elective ? `${i.class} · ${i.elective}` : i.group || i.class) : i.faculty,
    })),
  };
  try { await Bridge.setSchedule({ json: JSON.stringify(data) }); } catch { /* older app shell without the widget */ }
}
