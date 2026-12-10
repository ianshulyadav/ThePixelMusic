import { execFileSync } from "node:child_process";
import { appendFileSync, readFileSync } from "node:fs";
import { pathToFileURL } from "node:url";

const stable = /^[0-9]+(?:\.[0-9]+){0,2}$/;
const beta = /^[0-9]+(?:\.[0-9]+){0,2}-beta(?:[.-]?[0-9]+)?$/;
const versionFrom = (properties) => properties.match(/^APP_VERSION_NAME\s*=\s*(\S+)/m)?.[1];

function compareVersions(first, second) {
    function parts(version) {
        const [base, suffix] = version.split("-beta");
        const numbers = base.split(".").map(Number);
        return [numbers[0], numbers[1] ?? 0, numbers[2] ?? 0,
            suffix === undefined ? Infinity : Number(suffix.replace(/^[.-]/, ""))];
    }

    const left = parts(first);
    const right = parts(second);
    for (let i = 0; i < left.length; i++) {
        if (left[i] !== right[i]) return left[i] > right[i] ? 1 : -1;
    }
    return 0;
}

export function planRelease({ version, versionCode, ref, event, previousVersion, previousCommit,
                              versionedUniversal, existingRelease, latestStable, stableBase }) {
    if (!/^[0-9]+(?:\.[0-9]+){0,2}(?:[-+][0-9A-Za-z.-]+)?$/.test(version)) {
        throw new Error(`Invalid APP_VERSION_NAME: ${version}`);
    }
    let kind = "artifact";
    let apk = `pixelmusicv${version}.${versionCode}.apk`;
    let previous = previousCommit ?? "";
    if (ref.startsWith("refs/tags/")) {
        const tag = ref.slice("refs/tags/".length);
        if (!stable.test(version) || tag !== `v${version}`) {
            throw new Error(`Stable tag must match APP_VERSION_NAME (v${version})`);
        }
        if (existingRelease) {
            kind = "skip";
        } else {
            const latest = latestStable?.replace(/^v/, "");
            if (latest && stable.test(latest) && compareVersions(version, latest) <= 0) {
                throw new Error(`${tag} must be newer than the current stable release ${latestStable}`);
            }
            kind = "stable";
            previous = stableBase ?? "";
            if (!versionedUniversal) apk = "app-universal-release.apk";
        }
    } else if (event === "push") {
        const older = previousVersion && (stable.test(previousVersion) || beta.test(previousVersion));
        kind = beta.test(version) && older && compareVersions(version, previousVersion) > 0 ? "beta" : "commit";
    }
    return { kind, version, version_code: versionCode, apk, previous };
}

function command(tool, args) {
    return execFileSync(tool, args, { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] }).trim();
}

function optionalGit(...args) {
    try {
        return command("git", args);
    } catch (error) {
        if (error.status === 128 || error.status === 1) return "";
        throw error;
    }
}

function getReleaseTag(path) {
    try {
        return command("gh", ["api", `repos/ianshulyadav/PixelMusic/releases/${path}`, "--jq", ".tag_name"]);
    } catch (error) {
        if (error.stderr?.includes("(HTTP 404)")) return "";
        throw error;
    }
}

function main() {
    const version = versionFrom(readFileSync("gradle.properties", "utf8"));
    const versionCode = command("git", ["rev-list", "--count", "HEAD"]);
    const ref = process.env.GITHUB_REF ?? "";
    const event = process.env.EVENT_NAME;
    const previousCommit = process.env.BEFORE_SHA?.replace(/^0+$/, "");
    const previousVersion = previousCommit && versionFrom(optionalGit("show", `${previousCommit}:gradle.properties`));
    let existingRelease;
    let latestStable;
    let stableBase;
    if (ref === `refs/tags/v${version}` && stable.test(version)) {
        existingRelease = getReleaseTag(`tags/v${version}`);
        if (!existingRelease) {
            latestStable = getReleaseTag("latest");
            if (stable.test(latestStable.replace(/^v/, ""))) {
                stableBase = optionalGit("rev-parse", "--verify", `refs/tags/${latestStable}^{commit}`);
                if (!stableBase) {
                    const latestVersion = latestStable.replace(/^v/, "");
                    const commits = command("git", ["log", "--format=%H", "-S", `APP_VERSION_NAME=${latestVersion}`, "--", "gradle.properties"]);
                    stableBase = commits.split("\n").find(commit => commit &&
                        versionFrom(optionalGit("show", `${commit}:gradle.properties`)) === latestVersion);
                }
            }
        }
    }
    const plan = planRelease({
        version, versionCode, ref, event, previousVersion, previousCommit, existingRelease, latestStable, stableBase,
        versionedUniversal: process.env.VERSIONED_UNIVERSAL_APK === "true",
    });
    appendFileSync(process.env.GITHUB_OUTPUT, Object.entries(plan).map(([key, value]) => `${key}=${value}\n`).join(""));
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
    main();
}
