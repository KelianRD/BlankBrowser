const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const script = fs.readFileSync(__dirname + "/playback/playback.js", "utf8");
const manifest = require("./playback/manifest.json");
assert.deepEqual(manifest.content_scripts[0].matches, [
  "https://m.youtube.com/*", "https://www.youtube.com/*", "https://music.youtube.com/*"
]);
assert.equal(manifest.content_scripts[0].run_at, "document_start");

function setup(alreadyHandled = false) {
  const page = { __firefoxBackgroundVideoPlayback: alreadyHandled };
  const tracks = [];
  let listener;
  const document = {
    hidden: false,
    get visibilityState() { return this.hidden ? "hidden" : "visible"; },
    wrappedJSObject: page,
    querySelectorAll(selector) {
      assert.equal(selector, "video,audio");
      return tracks;
    }
  };
  vm.runInNewContext(script, {
    document, exportFunction: fn => fn,
    window: { addEventListener(name, callback, capture) {
      assert.equal(name, "visibilitychange");
      assert.equal(capture, true);
      listener = callback;
    }}
  });
  return { page, tracks, document, listener };
}
assert.equal(setup(true).listener, undefined);
const { page, tracks, document, listener } = setup();
function check(hidden, intercepted) {
  let stopped = false;
  listener({ stopImmediatePropagation() { stopped = true; } });
  assert.equal(stopped, intercepted);
  assert.equal(page.hidden, hidden);
  assert.equal(page.visibilityState, hidden ? "hidden" : "visible");
}
check(false, false);
document.hidden = true;
check(true, false);
const video = { paused: true, ended: false, pause() { this.paused = true; } };
tracks.push(video);
check(true, false);
video.paused = false;
check(false, true);
assert.equal(document.hidden, true);
assert.equal(video.paused, false);
document.hidden = false;
check(false, false);
document.hidden = true;
video.ended = true;
check(true, false);
video.ended = false;
document.inAndroidPipMode = true;
check(true, false);
assert.equal(video.paused, true);
console.log("Playback visibility, idle, manual pause, return, end, PiP close and compatibility checks passed");
