const assert = require("node:assert/strict");
const path = require("node:path");
const { chromium } = require("playwright");
const asset = name => path.join(__dirname, "protection", name);
const { content_scripts: scripts } = require(asset("manifest.json"));
assert.ok(scripts.every(script => script.all_frames && script.run_at === "document_start"));
assert.equal(scripts[0].world, "MAIN");

(async () => {
  const browser = await chromium.launch({executablePath: process.env.CHROMIUM || "/usr/bin/chromium", headless: true});
  try {
    const page = await browser.newPage();
    await page.route("**/*", route => route.fulfill({
      contentType: "text/html",
      body: '<script>window.blocked = window.open("https://popup.test/"); window.open("/local", "_self");</script><video controls></video><button class="ytp-remote-button">TV</button><button id="pay">Sign in</button><iframe srcdoc="<audio controls></audio>"></iframe>'
    }));
    const fs = require("node:fs");
    const init = "window.calls = []; window.open = (...args) => window.calls.push(args);\n";
    await page.addInitScript({content: init + scripts.flatMap(s => s.js).map(name => fs.readFileSync(asset(name), "utf8")).join("\n")});
    await page.goto("https://player.test/");
    await page.addStyleTag({path: asset("players.css")});
    const initial = await page.evaluate(() => {
      document.querySelector("#pay").onclick = () => window.open("/login", "_blank");
      return [window.blocked, window.calls];
    });
    assert.deepEqual(initial,[null,[["/local","_self"]]]);
    await page.click("#pay");
    assert.deepEqual(await page.evaluate(() => window.calls[1]), ["/login", "_blank"]);
    assert.equal(await page.locator(".ytp-remote-button").isVisible(), false);
    await page.evaluate(() => {
      document.body.insertAdjacentHTML("beforeend", '<button aria-label="Cast to device"></button><video id="new"></video>');
      document.querySelector("video").removeAttribute("disableremoteplayback");
      const element = document.createElement('media-player');
      element.attachShadow({mode:"open"}).innerHTML = "<google-cast-launcher>cast</google-cast-launcher>";
      document.body.appendChild(element);
    });
    assert.equal(await page.locator('[aria-label="Cast to device"]').isVisible(),false);
    assert.equal(await page.locator('google-cast-launcher').isVisible(),false);
    assert.equal(await page.locator("video[disableremoteplayback]").count(), 2);
    assert.equal(await page.frameLocator("iframe").locator("audio[disableremoteplayback]").count(), 1);
    assert.equal(await page.locator("video").first().evaluate(v => v.controls && v.controlsList.contains("noremoteplayback")), true);
    console.log("Popup, user action, self-navigation, cast buttons, dynamic media, embedded audio and shadow player passed");
  } finally { await browser.close(); }
})().catch(err => { console.error(err); process.exitCode = 1; });
