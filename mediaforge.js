import { homedir } from "node:os";
import { join } from "node:path";
import { readFileSync, existsSync } from "node:fs";
import { torrentio } from "./torrentio.js";
import { runJob } from "./jobs.js";
import { Failure } from "./download.js";

const [command, arg, id] = process.argv.slice(2);
const legacy = join(homedir(), ".streamx-v2");
const dir = existsSync(legacy) ? legacy : join(homedir(), ".mediaforge");
const controller = new AbortController();
for (const name of ["SIGINT", "SIGTERM"])
  process.once(name, () => controller.abort());
try {
  if (command === "--help") {
    console.log(
      "MediaForge\n  serve DIRECTORY\n  discover TYPE ID\n  download DEST < plan.json\n  status JOB_ID",
    );
  } else if (command === "serve" && arg) {
    const { serve } = await import("./local/server.js");
    const token =
      id === "--token-fd3" ? readFileSync(3, "utf8") : process.env.TORBOX_TOKEN;
    console.log("Private local link (do not share)");
    console.log(
      await serve({ destination: arg, dir, token, signal: controller.signal }),
    );
  } else if (command === "discover") {
    const sources = await torrentio(arg, id).catch((e) => {
      throw new Failure(e.message);
    });
    console.log(
      JSON.stringify(
        sources.map((s) => ({ type: arg, id, ...s })),
        null,
        2,
      ),
    );
    if (!sources.length) throw new Failure("No matching sources");
  } else if (command === "download" && arg) {
    const plan = JSON.parse(readFileSync(0, "utf8"));
    await runJob(plan, arg, {
      dir,
      token:
        id === "--token-fd3"
          ? readFileSync(3, "utf8")
          : process.env.TORBOX_TOKEN,
      signal: controller.signal,
      report: (job) => console.log(JSON.stringify(job)),
    });
  } else if (command === "status" && /^[a-f0-9]{64}$/.test(arg)) {
    console.log(readFileSync(join(dir, arg + ".json"), "utf8"));
  } else
    throw new Failure(
      "MediaForge • Use discover TYPE ID, download DEST < plan.json or status JOB_ID",
    );
} catch (e) {
  console.error(
    e instanceof Failure
      ? e.message
      : "Invalid input or inaccessible job storage",
  );
  process.exitCode = controller.signal.aborted ? 130 : 1;
}
