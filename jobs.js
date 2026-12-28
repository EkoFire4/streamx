import fs from "node:fs";
import { resolve, join } from "node:path";
import { createHash } from "node:crypto";
import { setTimeout as sleep } from "node:timers/promises";
import { torrentio } from "./torrentio.js";
import { download, Failure } from "./download.js";
import { recoverTorBoxTransfer } from "./torbox-transfer-status.js";
import { submitTorBoxCachedTransfer } from "./torbox-retrieval.js";
import { httpsUrl } from "./security.js";

export async function retrieve(
  input,
  dir,
  signal,
  fetcher = fetch,
  poll = 3000,
) {
  let error;
  const request = async (url, options) => {
    signal.throwIfAborted();
    try {
      const response = await fetcher(url, {
        ...options,
        signal: AbortSignal.any([signal, options.signal]),
      });
      if (!response.ok) error = new Failure("TorBox HTTP " + response.status);
      return response;
    } catch (e) {
      error = new Failure(
        e.name === "TimeoutError" ? "TorBox timeout" : "TorBox unavailable",
      );
      throw error;
    }
  };
  const claim = async (key) => {
    try {
      fs.writeFileSync(join(dir, key + ".claim"), "", {
        flag: "wx",
        mode: 0o600,
      });
      return true;
    } catch (e) {
      if (e.code === "EEXIST") return false;
      throw e;
    }
  };
  for (let i = 0; i < 41; i++) {
    const result = await recoverTorBoxTransfer(
      input.token,
      input.hash,
      input.expected,
      request,
    );
    signal.throwIfAborted();
    if (error) throw error;
    if (result.state === "playable") return result;
    if (result.state === "mismatch")
      throw new Failure("TorBox file identity mismatch");
    if (i === 0 && result.state === "unknown") {
      const submitted = await submitTorBoxCachedTransfer(input, {
        claim,
        fetcher: request,
      });
      signal.throwIfAborted();
      if (error) throw error;
      if (submitted.state === "blocked")
        throw new Failure("TorBox transfer blocked");
      if (submitted.state === "unknown")
        throw new Failure(
          "Cache or submission unconfirmed. Recheck library before retrying",
        );
    }
    await sleep(poll, undefined, { signal });
  }
  throw new Failure("TorBox pending or reserved. Rerun to reconcile");
}

export async function runJob(
  plan,
  output,
  { dir, token, signal, report, fetcher = fetch },
) {
  if (plan?.authorised !== true)
    throw new Failure("Explicit authorisation required");
  output = resolve(output);
  fs.mkdirSync(dir, { recursive: true, mode: 0o700 });
  const meta = fs.lstatSync(dir);
  if (!meta.isDirectory() || meta.uid !== process.getuid() || meta.mode & 0o077)
    throw new Failure("Private state directory required");
  const id = createHash("sha256").update(output).digest("hex");
  const file = join(dir, id + ".json"),
    lock = file + ".lock";
  try {
    fs.writeFileSync(lock, String(process.pid), { flag: "wx", mode: 0o600 });
  } catch {
    throw new Failure("Job locked. Check for a running download");
  }
  try {
    const provider = plan.integrity === "torbox-size";
    let { size, sha256 } = plan;
    const prior = fs.existsSync(file)
      ? JSON.parse(fs.readFileSync(file))
      : null;
    let sourceId;
    if (provider) {
      if ("url" in plan || "size" in plan || "sha256" in plan)
        throw new Failure(
          "TorBox size mode cannot override direct or pinned metadata",
        );
      sourceId = createHash("sha256")
        .update(
          JSON.stringify([
            plan.type,
            plan.id,
            plan.hash,
            plan.index,
            plan.path,
          ]),
        )
        .digest("hex");
      if (prior && prior.sourceId !== sourceId)
        throw new Failure("Destination reserved for another source");
      size = prior?.size;
      sha256 = prior?.observedSha256;
    } else {
      if (
        !Number.isSafeInteger(size) ||
        size < 1 ||
        typeof sha256 !== "string" ||
        !/^[a-f0-9]{64}$/.test(sha256)
      )
        throw new Failure("Expected byte size and SHA-256 required");
      if (
        prior &&
        (prior.sourceId || prior.sha256 !== sha256 || prior.size !== size)
      )
        throw new Failure("Destination reserved for another file");
    }
    const job = {
      id,
      size,
      sourceId,
      integrity: provider ? "torbox-size" : "pinned",
      ...(provider ? { observedSha256: sha256 } : { sha256 }),
      bytes: 0,
      runs: (prior?.runs || 0) + 1,
    };
    let last = 0;
    function update(change) {
      Object.assign(job, change);
      if (!change.state && Date.now() - last < 500) return;
      last = Date.now();
      fs.writeFileSync(file + ".tmp", JSON.stringify(job), { mode: 0o600 });
      fs.renameSync(file + ".tmp", file);
      report({ ...job });
    }
    try {
      const source = async () => {
        if (plan.url) {
          try {
            return httpsUrl(plan.url).href;
          } catch {
            throw new Failure("Invalid direct HTTPS URL");
          }
        }
        if (!token) throw new Failure("TORBOX_TOKEN required");
        const { type, id, hash, index, path } = plan;
        const sources = await torrentio(type, id, fetcher).catch((e) => {
          throw new Failure(e.message);
        });
        if (
          !sources.some(
            (s) => s.hash === hash && s.index === index && s.path === path,
          )
        )
          throw new Failure("Selected source no longer matches discovery");
        const result = await retrieve(
          {
            token,
            hash,
            authorised: true,
            consent: true,
            expected: { index, path, sizeBytes: size },
          },
          dir,
          signal,
          fetcher,
        );
        if (!Number.isSafeInteger(result.size) || result.size < 1)
          throw new Failure("TorBox did not supply a valid file size");
        if (size !== undefined && result.size !== size)
          throw new Failure("TorBox file size changed");
        size = result.size;
        return provider ? result : result.url;
      };
      await download({
        provider,
        resolve: source,
        output,
        size,
        sha256,
        signal,
        update,
        fetcher,
      });
    } catch (e) {
      const error = signal.aborted
        ? "Cancelled"
        : e instanceof Failure
          ? e.message
          : "Local job failure";
      update({ state: signal.aborted ? "cancelled" : "failed", error });
      throw new Failure(error);
    }
  } finally {
    fs.unlinkSync(lock);
  }
}
