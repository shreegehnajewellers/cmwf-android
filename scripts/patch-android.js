// Runs after `npx cap add android` (on GitHub's build machine). Puts the ᑕᗰᗯᖴ native bits into the
// freshly generated Android project: our Java code, permissions, link handling, icons, splash.
const fs = require("fs");
const path = require("path");

const ROOT = path.join(__dirname, "..");
const APP = path.join(ROOT, "android", "app");
const MAIN = path.join(APP, "src", "main");
const fail = (m) => { console.error("patch-android: " + m); process.exit(1); };
const read = (p) => fs.readFileSync(p, "utf8");
const write = (p, s) => fs.writeFileSync(p, s, "utf8");
function must(s, needle, what) { if (!s.includes(needle)) fail(`couldn't find ${what}`); }
function copyDir(from, to) {
  fs.mkdirSync(to, { recursive: true });
  for (const e of fs.readdirSync(from, { withFileTypes: true })) {
    const a = path.join(from, e.name), b = path.join(to, e.name);
    if (e.isDirectory()) copyDir(a, b); else fs.copyFileSync(a, b);
  }
}
function walk(dir, out = []) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) walk(p, out); else out.push(p);
  }
  return out;
}

if (!fs.existsSync(MAIN)) fail("android project not found — run `npx cap add android` first");

// 1. Java: our plugin + a MainActivity that registers it
const javaDir = path.join(MAIN, "java", "com", "cmwf", "app");
fs.mkdirSync(javaDir, { recursive: true });
for (const f of ["CmwfNativePlugin.java", "MainActivity.java"]) fs.copyFileSync(path.join(ROOT, "native", "java", f), path.join(javaDir, f));

// 2. AndroidManifest: permissions, keyboard resize, open ᑕᗰᗯᖴ links in the app
const mf = path.join(MAIN, "AndroidManifest.xml");
let m = read(mf);
must(m, "</manifest>", "</manifest>");
must(m, 'android:name=".MainActivity"', "MainActivity");
must(m, "</activity>", "</activity>");
const perms = [
  "android.permission.INTERNET",
  "android.permission.CAMERA",
  "android.permission.RECORD_AUDIO",
  "android.permission.MODIFY_AUDIO_SETTINGS",
  "android.permission.USE_BIOMETRIC",
  "android.permission.POST_NOTIFICATIONS",
  "android.permission.VIBRATE",
  "android.permission.WAKE_LOCK",
];
let add = perms.filter((p) => !m.includes(`"${p}"`)).map((p) => `    <uses-permission android:name="${p}" />`);
if (!m.includes("WRITE_EXTERNAL_STORAGE")) add.push('    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE" android:maxSdkVersion="28" />');
if (!m.includes("android.hardware.camera")) add.push('    <uses-feature android:name="android.hardware.camera" android:required="false" />');
m = m.replace("</manifest>", add.join("\n") + "\n</manifest>");
if (!m.includes("windowSoftInputMode")) m = m.replace('android:name=".MainActivity"', 'android:name=".MainActivity"\n            android:windowSoftInputMode="adjustResize"');
if (!m.includes('android:host="cmwf-2fo.pages.dev"')) {
  m = m.replace("</activity>", `    <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="https" android:host="cmwf-2fo.pages.dev" />
            </intent-filter>
        </activity>`);
}
write(mf, m);

// 3. Gradle: fingerprint library + a version number that goes up with every build
const gp = path.join(APP, "build.gradle");
let g = read(gp);
must(g, "dependencies {", "dependencies block");
if (!g.includes("androidx.biometric")) g = g.replace("dependencies {", 'dependencies {\n    implementation "androidx.biometric:biometric:1.1.0"');
const run = Number(process.env.GITHUB_RUN_NUMBER || 1);
g = g.replace(/versionCode\s+\d+/, `versionCode ${run}`).replace(/versionName\s+"[^"]*"/, `versionName "1.0.${run}"`);
write(gp, g);

// 4. Keep the status bar normal (Android 15 would otherwise draw the page under it)
const sp = path.join(MAIN, "res", "values", "styles.xml");
let s = read(sp);
if (!s.includes("windowOptOutEdgeToEdgeEnforcement")) {
  if (!s.includes("xmlns:tools")) s = s.replace("<resources>", '<resources xmlns:tools="http://schemas.android.com/tools">');
  s = s.replace(/(<style name="AppTheme\.NoActionBar(?:Launch)?"[^>]*>)/g,
    '$1\n        <item name="android:windowOptOutEdgeToEdgeEnforcement" tools:targetApi="35">true</item>');
  write(sp, s);
}

// 5. Icons (the exact ᑕᗰᗯᖴ logo) and splash
const res = path.join(MAIN, "res");
const adaptive = path.join(res, "mipmap-anydpi-v26");
if (fs.existsSync(adaptive)) fs.rmSync(adaptive, { recursive: true, force: true });
for (const f of walk(res)) if (/ic_launcher_foreground\.(png|webp)$|ic_launcher_background\.xml$/.test(f)) fs.rmSync(f);
copyDir(path.join(ROOT, "native", "res"), res);
const splash = path.join(ROOT, "native", "splash", "splash.png");
let n = 0;
for (const f of walk(res)) if (path.basename(f) === "splash.png") { fs.copyFileSync(splash, f); n++; }

console.log(`patch-android: done (${add.length} permissions, ${n} splash images, version 1.0.${run})`);
