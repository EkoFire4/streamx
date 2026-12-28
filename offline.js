// Use the browser's download manager when direct-to-disk streaming isn't available.
export function downloadName(path) {
  const name = path
    .split(/[\\/]/)
    .pop()
    .normalize("NFC")
    .replace(/[^a-zA-Z0-9._ -]/g, "_")
    .replace(/^[. ]+/, "");
  return "MediaForge-" + name.slice(-160);
}

export async function saveOffline(
  url,
  size,
  file,
  signal,
  progress,
  request = fetch,
) {
  if (!Number.isSafeInteger(size) || size < 1) throw Error("size");
  const out = await file.createWritable();
  let written = 0;
  try {
    for (let attempt = 0; attempt < 3; attempt++) {
      signal.throwIfAborted();
      const headers = written ? { Range: "bytes=" + written + "-" } : {};
      let response;
      try {
        response = await request(url, {
          signal,
          headers,
          redirect: "error",
          cache: "no-store",
          referrerPolicy: "no-referrer",
        });
      } catch {
        signal.throwIfAborted();
        if (attempt === 2) throw Error("network");
        continue;
      }
      if (!response.ok) {
        await response.body?.cancel();
        if ([502, 503, 504].includes(response.status) && attempt < 2) {
          await new Promise((resolve) =>
            setTimeout(resolve, 1000 * (attempt + 1)),
          );
          continue;
        }
        throw Error("HTTP " + response.status);
      }
      if (
        !response.body ||
        response.status !== (written ? 206 : 200) ||
        (written &&
          response.headers.get("content-range") !==
            "bytes " + written + "-" + (size - 1) + "/" + size) ||
        (response.headers.has("content-length") &&
          Number(response.headers.get("content-length")) !== size - written) ||
        !response.headers.get("content-disposition")?.startsWith("attachment;")
      ) {
        await response.body?.cancel();
        throw Error("mismatch");
      }
      const reader = response.body.getReader();
      try {
        while (true) {
          signal.throwIfAborted();
          let chunk;
          try {
            chunk = await reader.read();
          } catch {
            break;
          }
          if (chunk.done) break;
          if (written + chunk.value.byteLength > size) throw Error("mismatch");
          await out.write(chunk.value);
          written += chunk.value.byteLength;
          progress(written, attempt);
        }
      } finally {
        await reader.cancel().catch(() => {});
      }
      signal.throwIfAborted();
      if (written === size) {
        await out.close();
        return;
      }
    }
    throw Error("incomplete");
  } catch (error) {
    await out.abort().catch(() => {});
    throw error;
  }
}

export function wireOffline(choices, select) {
  const button = document.getElementById("offline-save");
  const cancel = document.getElementById("offline-cancel");
  const status = document.getElementById("offline-status");
  const bar = document.getElementById("offline-progress");
  status.textContent = "";
  bar.hidden = true;
  button.onclick = async () => {
    const source = choices[select.selectedIndex];
    const size = source.behaviorHints.videoSize;
    const name = downloadName(source.behaviorHints.filename);
    const url = source.url + "?download=1";
    if (!window.showSaveFilePicker) {
      const a = document.createElement("a");
      a.href = url;
      a.download = name;
      a.referrerPolicy = "no-referrer";
      a.click();
      status.textContent =
        "Check your browser downloads for progress, cancellation and completion.";
      return;
    }
    const control = new AbortController();
    const locks = [
      button,
      select,
      document.getElementById("test-sources"),
      document.getElementById("probe-media"),
    ];
    for (const el of locks) el.disabled = true;
    cancel.onclick = () => control.abort();
    try {
      const file = await window.showSaveFilePicker({ suggestedName: name });
      bar.max = size;
      bar.value = 0;
      bar.hidden = cancel.hidden = false;
      status.textContent = "Preparing download…";
      await saveOffline(url, size, file, control.signal, (bytes, attempt) => {
        bar.value = bytes;
        status.textContent =
          (attempt ? "Resuming · " : "") +
          ((bytes / size) * 100).toFixed(1) +
          "% · " +
          (bytes / 1e6).toFixed(1) +
          " of " +
          (size / 1e6).toFixed(1) +
          " MB";
      });
      status.textContent = "Saved for offline viewing · " + name;
    } catch (e) {
      status.textContent =
        control.signal.aborted || e.name === "AbortError"
          ? "Download cancelled."
          : /^HTTP [0-9]{3}$/.test(e.message)
            ? "Download failed (" + e.message + "). Refresh sources and retry."
            : "Download incomplete. Check storage and refresh sources before retrying.";
    } finally {
      cancel.hidden = true;
      for (const el of locks) el.disabled = false;
    }
  };
}
export const offlineScript = `const downloadName=${downloadName},saveOffline=${saveOffline},wireOffline=${wireOffline};`;
