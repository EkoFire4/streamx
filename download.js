import fs from "node:fs";
import { createHash } from "node:crypto";
import { spawn } from "node:child_process";
import { setTimeout as sleep } from "node:timers/promises";
import { httpsUrl } from "./security.js";

export class Failure extends Error {}
const digest = async (path, signal) => {
  const hash = createHash("sha256");
  for await (const chunk of fs.createReadStream(path, { signal }))
    hash.update(chunk);
  return hash.digest("hex");
};

function decode(path, signal) {
  return new Promise((resolve, reject) => {
    // Limit demuxers to media containers and disable remote protocols.
    const child = spawn(
      "ffmpeg",
      [
        "-v",
        "error",
        "-xerror",
        "-abort_on",
        "empty_output",
        "-protocol_whitelist",
        "file",
        "-format_whitelist",
        "mov,matroska,webm,avi,ogg",
        "-i",
        path,
        "-map",
        "0:V:0",
        "-map",
        "0:a?",
        "-f",
        "null",
        "-",
      ],
      { signal, stdio: "ignore", env: { PATH: process.env.PATH } },
    );
    child.on("error", () => reject(new Failure("Cannot run ffmpeg")));
    child.on("close", (code) =>
      code === 0 ? resolve() : reject(new Failure("Media decode failed")),
    );
  });
}

async function transfer(url, part, size, signal, progress, fetcher, resume) {
  let offset = resume && fs.existsSync(part) ? fs.statSync(part).size : 0;
  if (offset === size) return;
  if (offset > size) offset = 0;
  const timeout = new AbortController();
  let timer;
  function reset() {
    clearTimeout(timer);
    timer = setTimeout(() => timeout.abort(), 30000);
  }
  reset();
  try {
    const r = await fetcher(httpsUrl(url), {
      headers: {
        "accept-encoding": "identity",
        ...(offset ? { range: "bytes=" + offset + "-" } : {}),
      },
      redirect: "error",
      signal: AbortSignal.any([signal, timeout.signal]),
    });
    if (r.status === 200) offset = 0;
    else if (r.status === 206) {
      if (
        r.headers.get("content-range") !==
        "bytes " + offset + "-" + (size - 1) + "/" + size
      )
        throw new Failure("Invalid resume range");
    } else if ([408, 429].includes(r.status) || r.status >= 500) throw Error();
    else throw new Failure("Download HTTP " + r.status);
    if (
      r.headers.has("content-length") &&
      Number(r.headers.get("content-length")) !== size - offset
    )
      throw new Failure("Unexpected file size");
    const fd = fs.openSync(
      part,
      fs.constants.O_WRONLY |
        fs.constants.O_CREAT |
        fs.constants.O_NOFOLLOW |
        (offset ? fs.constants.O_APPEND : fs.constants.O_TRUNC),
      0o600,
    );
    try {
      for await (const chunk of r.body) {
        signal.throwIfAborted();
        reset();
        if (offset + chunk.length > size)
          throw new Failure("File exceeds expected size");
        for (let i = 0; i < chunk.length; )
          i += fs.writeSync(fd, chunk, i, chunk.length - i);
        offset += chunk.length;
        progress(offset);
      }
      fs.fsyncSync(fd);
    } finally {
      fs.closeSync(fd);
    }
    if (offset !== size) throw Error();
  } finally {
    clearTimeout(timer);
    timeout.abort();
  }
}

export async function download({
  resolve,
  provider = false,
  output,
  size,
  sha256,
  signal,
  update,
  fetcher = fetch,
  delay = 1000,
}) {
  if (
    !provider &&
    (!Number.isSafeInteger(size) ||
      size < 1 ||
      !/^([a-f0-9]{64})$/.test(sha256))
  )
    throw new Failure("Expected byte size and SHA-256 required");
  const legacy = output + ".streamx-part";
  const part = fs.lstatSync(legacy, { throwIfNoEntry: false }) ? legacy : output + ".mediaforge-part";
  if (fs.lstatSync(part, { throwIfNoEntry: false })?.isSymbolicLink())
    throw new Failure("Unsafe partial file");
  if (fs.existsSync(output)) throw new Failure("Destination exists");
  for (let attempt = 1; attempt <= 3; attempt++) {
    signal.throwIfAborted();
    update({ state: "resolving", attempt });
    try {
      const resolved = await resolve();
      const url = provider ? resolved.url : resolved;
      if (provider) {
        if (
          !Number.isSafeInteger(resolved.size) ||
          resolved.size < 1 ||
          (size !== undefined && size !== resolved.size)
        )
          throw new Failure("Invalid or inconsistent provider size");
        size = resolved.size;
      }
      update({ state: "downloading", size });
      await transfer(
        url,
        part,
        size,
        signal,
        (bytes) => update({ bytes }),
        fetcher,
        Boolean(sha256),
      );
      break;
    } catch (e) {
      signal.throwIfAborted();
      if (e instanceof Failure) throw e;
      if (e.code === "ENOSPC" || e.code === "EACCES")
        throw new Failure("Destination full or inaccessible");
      if (attempt === 3)
        throw new Failure(
          "Network error or interrupted transfer after 3 attempts",
        );
      update({ state: "retrying" });
      await sleep(delay * attempt, undefined, { signal });
    }
  }
  update({ state: "verifying", bytes: size });
  const observedSha256 = await digest(part, signal);
  if (sha256 && observedSha256 !== sha256) {
    fs.unlinkSync(part);
    throw new Failure("SHA-256 mismatch");
  }
  await decode(part, signal);
  signal.throwIfAborted();
  fs.linkSync(part, output);
  fs.unlinkSync(part);
  update({ state: "complete", observedSha256 });
}
