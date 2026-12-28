#!/usr/bin/env node
import { appendFileSync } from "node:fs";
import { Exit, fail, guard, run } from "./lib/cli.ts";

const officialRepository = "PaulWoitaschek/Voice";
const appDbPath = "core/data/impl/src/main/kotlin/voice/core/data/repo/internals/AppDb.kt";

interface Version {
  major: number;
  minor: number;
  patch: number;
}

interface PatchTag {
  official: Version;
  patch: number;
  tag: string;
}

function versionString(version: Version): string {
  return `${version.major}.${version.minor}.${version.patch}`;
}

function parseVersion(version: string): Version | undefined {
  const base = version.replace(/^v/, "").split("-")[0]!;
  const split = base
    .split(".")
    .filter((part) => /^[+-]?\d+$/.test(part) && Number.isSafeInteger(Number(part)))
    .map(Number);
  return split.length === 3 ? { major: split[0]!, minor: split[1]!, patch: split[2]! } : undefined;
}

// format: "26.12.5" and "26.12.5-5449966" both give "26.12.5". "personal" gives undefined.
function officialVersion(tag: string): string | undefined {
  const version = parseVersion(tag);
  return version ? versionString(version) : undefined;
}

// format: Counts "26.12.5-patch-2" and the variants that a draft or a hand-made tag can produce,
// like "26.12.5-patch-02" or "26.12.5-patch-2-draft".
function patchNumber(tag: string, official: string): number | undefined {
  const prefix = `${official}-patch-`;
  if (!tag.startsWith(prefix)) return undefined;
  const rest = tag.slice(prefix.length);
  const digits = /^\d+/.exec(rest)?.[0];
  if (!digits) return undefined;
  if (rest.length > digits.length && rest[digits.length] !== "-") return undefined;
  const patch = Number.parseInt(digits, 10);
  return Number.isSafeInteger(patch) ? patch : undefined;
}

function nextTag(official: string, takenTags: string[]): string {
  const patches = takenTags
    .map((tag) => patchNumber(tag, official))
    .filter((patch): patch is number => patch !== undefined);
  const lastPatch = patches.length ? Math.max(...patches) : 0;
  return `${official}-patch-${lastPatch + 1}`;
}

function parsePatchTag(tag: string): PatchTag | undefined {
  const match = /^(.+)-patch-(\d+)(?:-.*)?$/.exec(tag);
  if (!match) return undefined;
  const official = parseVersion(match[1]!);
  const patch = Number.parseInt(match[2]!, 10);
  if (!official || !Number.isSafeInteger(patch)) return undefined;
  return { official, patch, tag };
}

function compareVersions(a: Version, b: Version): number {
  return a.major - b.major || a.minor - b.minor || a.patch - b.patch;
}

function latestForkTag(gitTags: string[]): PatchTag | undefined {
  const patchTags = gitTags.map(parsePatchTag).filter((tag): tag is PatchTag => tag !== undefined);
  if (!patchTags.length) return undefined;
  return patchTags.reduce((best, item) => {
    const byVersion = compareVersions(item.official, best.official);
    return byVersion > 0 || (byVersion === 0 && item.patch > best.patch) ? item : best;
  });
}

function runCommand(...args: string[]): string {
  const result = run(args[0]!, args.slice(1));
  const output = (result.stdout + result.stderr).trim();
  if (result.status !== 0) {
    fail(`Command ${args.join(" ")} failed with exit ${result.status}${output ? `\n${output}` : ""}`);
  }
  return output;
}

function runStatus(...args: string[]): number {
  return run(args[0]!, args.slice(1)).status;
}

function gitTags(): string[] {
  return runCommand("git", "tag").split("\n").filter((tag) => tag.trim() !== "");
}

function takenTags(): string[] {
  // platform: A draft gets its tag only when it's published, but its version name is already taken.
  const releaseTags = runCommand("gh", "release", "list", "--json", "tagName", "--jq", ".[].tagName")
    .split("\n")
    .filter((tag) => tag.trim() !== "");
  return [...gitTags(), ...releaseTags];
}

function latestOfficialVersion(): string {
  const tag = runCommand("gh", "release", "view", "--repo", officialRepository, "--json", "tagName", "--jq", ".tagName");
  const version = officialVersion(tag);
  if (!version) {
    fail(`Cannot read a version from the upstream release tag '${tag}'`);
  }
  return version;
}

function appDbVersion(ref: string): number {
  const source = runCommand("git", "show", `${ref}:${appDbPath}`);
  const match = /const val VERSION = (\d+)/.exec(source);
  if (!match) {
    fail(`Cannot read AppDb.VERSION at ${ref}.`);
  }
  return Number(match[1]);
}

function checkPreviousRelease() {
  const previous = latestForkTag(gitTags());
  if (!previous) return;
  if (runStatus("git", "merge-base", "--is-ancestor", previous.tag, "HEAD") !== 0) {
    fail(`HEAD does not contain the previous fork release ${previous.tag}. Merge it before releasing.`);
  }
  const previousDb = appDbVersion(previous.tag);
  const currentDb = appDbVersion("HEAD");
  if (currentDb < previousDb) {
    fail(
      `AppDb.VERSION at HEAD is ${currentDb}, lower than ${previousDb} at ${previous.tag}. ` +
        "Installing this release over the previous one would crash on startup.",
    );
  }
}

// compat: Codes count the minutes since the switch from codes derived from the version name, whose
// highest one on Play or on a tester's phone was 5411002. So each build gets a higher code than
// every build before it, without looking up which codes are taken.
const MINUTE_CODES_START = new Date("2026-11-13T20:00:00Z");
const FIRST_MINUTE_CODE = 5411003;

// guard: A clock that is far ahead would hand out codes that later builds can't go above.
const LATEST_PLAUSIBLE_BUILD = new Date("2040-01-01T00:00:00Z");

function versionCode(now: Date): number {
  if (now < MINUTE_CODES_START) {
    fail(`The clock says ${now.toISOString()}, before the version codes start at ${MINUTE_CODES_START.toISOString()}.`);
  }
  if (now >= LATEST_PLAUSIBLE_BUILD) {
    fail(`The clock says ${now.toISOString()}, not before ${LATEST_PLAUSIBLE_BUILD.toISOString()}. Is the clock wrong?`);
  }
  return FIRST_MINUTE_CODE + Math.floor((now.getTime() - MINUTE_CODES_START.getTime()) / 60_000);
}

function testEqual(actual: string | number | undefined, expected: string | number | undefined, label: string) {
  if (actual !== expected) {
    fail(`${label}: expected ${expected} but got ${actual}`);
  }
}

function tests() {
  const testTag = (official: string, taken: string[], expectedTag: string) => {
    testEqual(nextTag(official, taken), expectedTag, `nextTag(${official}, ${taken.join(",")})`);
  };
  testTag("26.12.5", [], "26.12.5-patch-1");
  testTag("26.12.5", ["26.12.5-patch-1"], "26.12.5-patch-2");
  testTag(
    "26.12.5",
    ["26.12.5-patch-1", "26.12.5-patch-2", "26.11.1-5411104", "personal"],
    "26.12.5-patch-3",
  );
  testTag("26.12.6", ["26.12.5-patch-4"], "26.12.6-patch-1");
  testTag("26.12.5", ["26.12.50-patch-1"], "26.12.5-patch-1");
  testTag("26.12.5", ["26.12.5-patch-01"], "26.12.5-patch-2");
  testTag("26.12.5", ["26.12.5-patch-1-draft"], "26.12.5-patch-2");

  testEqual(officialVersion("26.12.5-5449966"), "26.12.5", "officialVersion release tag");
  testEqual(officialVersion("personal"), undefined, "officialVersion personal tag");
  testEqual(
    latestForkTag(["26.12.5-patch-1", "26.12.5-patch-2", "26.11.1-5411104", "personal"])?.tag,
    "26.12.5-patch-2",
    "latestForkTag same official version",
  );
  testEqual(
    latestForkTag(["26.12.5-patch-4", "26.12.6-patch-1"])?.tag,
    "26.12.6-patch-1",
    "latestForkTag newer official version",
  );
  testEqual(latestForkTag(["personal", "26.11.1-5411104"])?.tag, undefined, "latestForkTag no patch tags");

  const testCode = (now: string, expectedCode: number) => {
    testEqual(versionCode(new Date(now)), expectedCode, `versionCode(${now})`);
  };
  testCode("2026-11-13T20:00:00Z", 5411003);
  testCode("2026-11-13T20:00:59Z", 5411003);
  testCode("2026-11-14T20:00:00Z", 5412443);
  testCode("2039-12-31T23:59:00Z", 12317482);

  const testRejected = (now: string) => {
    let code: number;
    try {
      code = versionCode(new Date(now));
    } catch (error) {
      if (error instanceof Exit) {
        return;
      }
      throw error;
    }
    fail(`Expected no code at ${now} but got ${code}`);
  };
  testRejected("2026-11-13T19:59:59Z");
  testRejected("2040-01-01T00:00:00Z");
}

function release() {
  const now = new Date();
  const official = latestOfficialVersion();
  const tag = nextTag(official, takenTags());
  checkPreviousRelease();
  const code = versionCode(now);
  const githubOutput = process.env.GITHUB_OUTPUT;

  console.log(`Official base: ${official}`);
  console.log(`Release tag: ${tag}`);

  if (githubOutput?.trim()) {
    appendFileSync(githubOutput, `tag=${tag}\nversion_name=${tag}\nversion_code=${code}\n`);
  }
}

await guard(() => {
  if (process.argv.slice(2).includes("--test")) {
    tests();
  } else {
    release();
  }
});
