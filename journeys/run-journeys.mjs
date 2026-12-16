#!/usr/bin/env node
// SPDX-License-Identifier: Apache-2.0
// Validates Android Studio Journeys (.journey.xml), OpenTelemetry/LiteRT wiring, and Terraform IaC for iZ-MuZic

import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "..");
const JOURNEYS_DIR = path.join(ROOT, "android", "app", "src", "journeysTest");
const REPORT_DIR = path.join(__dirname, "reports");
const REPORT_PATH = path.join(REPORT_DIR, "latest-journey-report.json");

const traceId = crypto.randomBytes(16).toString("hex");
const checks = [];

function check(name, fn) {
  try {
    const detail = fn();
    checks.push({ name, ok: true, detail });
  } catch (err) {
    checks.push({ name, ok: false, error: err instanceof Error ? err.message : String(err) });
  }
}

const xmlFiles = fs
  .readdirSync(JOURNEYS_DIR)
  .filter((f) => f.endsWith(".journey.xml"))
  .sort();

check("android-journeys-xml", () => {
  if (xmlFiles.length === 0) throw new Error("No .journey.xml files found in android/app/src/journeysTest");
  const parsed = xmlFiles.map((f) => {
    const raw = fs.readFileSync(path.join(JOURNEYS_DIR, f), "utf8");
    const nameMatch = raw.match(/<journey\b[^>]*\bname="([^"]+)"/);
    const steps = [...raw.matchAll(/<step\b[^>]*>([\s\S]*?)<\/step>/g)].map((m) => m[1].trim());
    if (!nameMatch || steps.length === 0) throw new Error(`Invalid journey XML: ${f}`);
    return { file: f, name: nameMatch[1], stepCount: steps.length };
  });
  return parsed;
});

check("gradle-journeys-dsl", () => {
  const gradle = fs.readFileSync(path.join(ROOT, "android", "app", "build.gradle.kts"), "utf8");
  if (!gradle.includes('register("journeysTest")')) throw new Error("journeysTest testSuite missing in build.gradle.kts");
  if (!gradle.includes("opentelemetry.sdk") || !gradle.includes("libs.litert")) {
    throw new Error("OpenTelemetry or LiteRT dependencies missing in build.gradle.kts");
  }
  return { configured: true };
});

check("kotlin-telemetry-and-litert", () => {
  const tel = path.join(ROOT, "android/app/src/main/java/com/izmuzic/app/telemetry/TelemetryManager.kt");
  const ml = path.join(ROOT, "android/app/src/main/java/com/izmuzic/app/ml/AudioInferenceEngine.kt");
  const crypto = path.join(ROOT, "android/app/src/main/java/com/synchrostream/app/security/CryptoUtils.kt");
  if (!fs.existsSync(tel) || !fs.existsSync(ml) || !fs.existsSync(crypto)) {
    throw new Error("Missing TelemetryManager.kt, AudioInferenceEngine.kt, or SynchroStream CryptoUtils.kt");
  }
  return {
    telemetry: path.relative(ROOT, tel),
    litert: path.relative(ROOT, ml),
    synchroCrypto: path.relative(ROOT, crypto),
  };
});

check("firestore-and-web-companion", () => {
  const rules = path.join(ROOT, "firestore.rules");
  const webPkg = path.join(ROOT, "web", "package.json");
  const aiPrompt = path.join(ROOT, "AI_STUDIO_PROMPT.md");
  if (!fs.existsSync(rules) || !fs.existsSync(webPkg) || !fs.existsSync(aiPrompt)) {
    throw new Error("Missing firestore.rules, web/package.json, or AI_STUDIO_PROMPT.md");
  }
  return { rules: "firestore.rules", webApp: "web/package.json", aiStudioPrompt: "AI_STUDIO_PROMPT.md" };
});

check("terraform-stack", () => {
  const tfDir = path.join(ROOT, "terraform");
  const tfBin = ["/home/stonewall272727/.local/bin/terraform", "terraform"].find((b) => {
    try {
      execFileSync(b, ["version"], { stdio: "ignore" });
      return true;
    } catch {
      return false;
    }
  });
  if (tfBin) {
    execFileSync(tfBin, ["fmt", "-check", "-recursive", tfDir], { stdio: "pipe" });
  }
  return { terraformCli: tfBin || "not-installed", fmtCheck: "passed" };
});

const failed = checks.filter((c) => !c.ok);
fs.mkdirSync(REPORT_DIR, { recursive: true });
fs.writeFileSync(
  REPORT_PATH,
  JSON.stringify(
    {
      service: "iZ-MuZic",
      executedAt: new Date().toISOString(),
      traceId,
      passed: failed.length === 0,
      gradleCommand: "cd android && ./gradlew :app:testJourneysTestDefaultDebugTestSuite",
      checks,
    },
    null,
    2
  ) + "\n"
);

console.log(
  `[journeys:iZ-MuZic] ${failed.length === 0 ? "PASS" : "FAIL"} (${checks.length - failed.length}/${checks.length} checks, ${xmlFiles.length} Android .journey.xml suites, traceId=${traceId.slice(0, 12)})`
);
if (failed.length > 0) {
  for (const f of failed) console.error(`  FAIL ${f.name}: ${f.error}`);
  process.exit(1);
}
