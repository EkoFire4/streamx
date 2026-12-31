const el = (id) => document.getElementById(id);
const key = location.hash.slice(1) || sessionStorage.getItem("session");
if (key) sessionStorage.setItem("session", key);
history.replaceState(null, "", "/");
let connected = false;
async function api(action, params = {}) {
  const res = await fetch("/api", {
    method: "POST",
    headers: {
      Authorization: "Bearer " + key,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ action, ...params }),
  });
  const data = await res.json();
  if (!res.ok) throw Error(data.error);
  return data;
}
function error(e) {
  el("notice").textContent = e.message;
}
function add(parent, tag, text = "") {
  const node = document.createElement(tag);
  node.textContent = text;
  parent.append(node);
  return node;
}
async function control(action, params) {
  el("notice").textContent = "";
  try {
    await api(action, { ...params, consent: el("rights").checked });
    await refresh();
  } catch (e) {
    error(e);
  }
}
function row(parent, title, detail, label, callback) {
  const article = add(parent, "article"),
    body = add(article, "div");
  add(body, "b", title);
  add(body, "p", detail);
  if (label) {
    const button = add(article, "button", label);
    button.onclick = callback;
    button.disabled = !callback;
  }
  return body;
}
function format() {
  for (const id of ["season", "episode"]) {
    el(id).parentElement.hidden = el(id).disabled =
      el("type").value === "movie";
    el(id).required = !el(id).disabled;
  }
}
el("type").onchange = format;
format();
el("film").onclick = () => {
  el("type").value = "movie";
  el("titleId").value = "tt2285752";
  format();
};
el("show").onclick = () => {
  el("type").value = "series";
  el("titleId").value = "tt0052442";
  el("season").value = 1;
  el("episode").value = 2;
  format();
};
el("sample").onclick = () => control("start", { choice: "sample" });
el("search").onsubmit = async (event) => {
  event.preventDefault();
  const type = el("type").value,
    id =
      el("titleId").value +
      (type === "series"
        ? ":" + el("season").value + ":" + el("episode").value
        : "");
  el("results").hidden = false;
  el("list").replaceChildren();
  el("summary").textContent = "Searching Torrentio…";
  el("notice").textContent = "";
  const submit = el("search").querySelector("button");
  submit.disabled = true;
  try {
    const sources = await api("search", { type, id });
    el("summary").textContent = sources.length + " matching sources · " + id;
    for (const s of sources)
      row(
        el("list"),
        s.path,
        (s.quality ? s.quality + "p" : "Unknown resolution") +
          " · " +
          s.seeds +
          " seeds",
        connected ? "Download" : "TorBox required",
        connected ? () => control("start", { choice: s.choice }) : null,
      );
  } catch (e) {
    el("summary").textContent = "Search failed";
    error(e);
  } finally {
    submit.disabled = false;
  }
};
let last;
async function refresh() {
  const state = await api("status");
  connected = state.connected;
  el("account").textContent = connected
    ? "TorBox key loaded"
    : "Local only · TorBox key absent";
  const signature = JSON.stringify(state.jobs);
  if (signature === last) return;
  last = signature;
  el("jobs").replaceChildren();
  for (const j of state.jobs) {
    const retry = ["cancelled", "failed"].includes(j.state);
    const body = row(
      el("jobs"),
      j.name,
      [
        j.state,
        j.error,
        (j.bytes / 1e6).toFixed(1) +
          " MB" +
          (j.size ? " / " + (j.size / 1e6).toFixed(1) + " MB" : ""),
      ]
        .filter(Boolean)
        .join(" · "),
      retry ? "Retry" : j.state === "complete" ? "" : "Cancel",
      () => control(retry ? "retry" : "cancel", { name: j.name }),
    );
    const progress = add(body, "progress");
    if (j.size) {
      progress.max = j.size;
      progress.value = j.bytes;
    }
  }
}
async function poll() {
  try {
    await refresh();
  } catch (e) {
    error(e);
    el("account").textContent = "Disconnected";
  } finally {
    setTimeout(poll, 1200);
  }
}
poll();
