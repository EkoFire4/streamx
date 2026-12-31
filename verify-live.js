// Run explicitly outside offline CI. Only the W3C fixture is downloaded.
import { readFileSync } from "node:fs";
import assert from "node:assert/strict";
import { torrentio } from "./torrentio.js";
import { spawnSync } from "node:child_process";
import { createHash } from "node:crypto";
import { createReadStream } from "node:fs";

const output = process.argv[2];
assert.ok(output, "Supply a new destination for Big Buck Bunny");
for (const [type, id, title] of [
  ["movie", "tt2285752", /tears.of.steel/i],
  ["series", "tt0052442:1:2", /one.step.beyond.*s01e02/i],
]) {
  const sources = await torrentio(type, id);
  assert.ok(
    sources.some((s) => title.test(s.path)),
    "Expected title missing",
  );
  console.log(type, id, sources.length, "usable candidates");
}
const fixture = readFileSync(new URL("./bunny.json", import.meta.url));
const result = spawnSync(
  process.execPath,
  [...process.execArgv, "mediaforge.js", "download", output],
  { input: fixture, stdio: ["pipe", "inherit", "inherit"] },
);
assert.equal(result.status, 0);
const hash = createHash("sha256");
for await (const chunk of createReadStream(output)) hash.update(chunk);
assert.equal(hash.digest("hex"), JSON.parse(fixture).sha256);
