const assert = require("node:assert/strict");
const { chromium } = require("playwright");
const manifest = require("./hub/bridge/manifest.json");
assert.equal(manifest.content_scripts.length,1);
assert.ok(!manifest.content_scripts[0].all_frames);
(async () => {
  const b = await chromium.launch({executablePath: process.env.CHROMIUM || "/usr/bin/chromium",headless:true});
  try {
    const page=await b.newPage();
    await page.route("**/*",route=>route.fulfill({ contentType:"text/html",body:
      '<main><nav><p>Navigation</p></nav><h1>Research</h1><p id="a">A useful passage</p>'+
      '<h2>Results</h2><p>Forty observations</p><aside><p>Ads</p></aside><p hidden>Secret</p>'+
      '<form><p>Form content</p><label>City<input name="town"></label><input id="card"><button>Send</button></form></main>'}));
    await page.goto("https://article.test/");
    await page.evaluate(()=>{
      window.submits=0;
      document.querySelector("form").onsubmit=e=>{e.preventDefault(); window.submits++};
      window.browser={ runtime:{connectNative:name=>{
        if(name!=="blankHub") throw Error(name);
        return {onMessage:{addListener:fn=>window.recv=fn},onDisconnect:{addListener(){}},
          postMessage:result=>window.response=result, disconnect(){}};
      }}};
    });
    await page.addScriptTag({path:__dirname+"/hub/bridge/hub.js"});
    const ask=(op,extra={})=>page.evaluate(({op,extra})=>{
      window.response=null;
      window.recv({op,page:location.href,id:"request",...extra});
      return window.response;
    },{op,extra});
    assert.equal((await ask("read")).value,
      "[Section 1] Research\n[Section 1] A useful passage\n[Section 2] Results\n[Section 2] Forty observations");
    assert.equal(await ask("read",{page:"https://another.test/"}),null);
    await page.evaluate(()=>getSelection().selectAllChildren(document.querySelector("#a")));
    assert.equal((await ask("selection")).value,"A useful passage");
    await page.evaluate(()=>document.querySelector("main").insertAdjacentHTML("beforeend","<p>Later results</p>"));
    assert.ok((await ask("read")).value.includes("Later results"));
    assert.equal((await ask("fill",{field:"card",value:"test"})).error,"unavailable");
    assert.ok((await ask("fill",{field:"City",value:"Lyon"})).value.includes("filled"));
    assert.equal(await page.inputValue("[name=town]"),"Lyon");
    assert.equal((await ask("fill",{field:"City",value:"Paris"})).error,"unavailable");
    assert.equal(await page.evaluate(()=>window.submits),0);
    await page.evaluate(()=>{
      getSelection().removeAllRanges();
      history.pushState(null,"","/new");
    });
    assert.equal((await ask("selection")).value,"");
    await page.evaluate(()=>document.querySelector("main").insertAdjacentHTML("beforeend",
      '<p>Nested <span contenteditable="true">private</span></p>'));
    assert.ok(!(await ask("read")).value.includes("private"));
    for(const html of ['<input type=password>','<input autocomplete="cc-number">','<div class="g-recaptcha"></div>']){
      await page.evaluate(x=>document.body.insertAdjacentHTML("beforeend",x),html);
      for(const op of ["read","selection","fill"]) assert.equal((await ask(op)).error,"protected");
      await page.evaluate(()=>document.body.lastElementChild.remove());
    }
    console.log("Hub DOM fixture passed, including extraction, selection, stale-page rejection, form safety and protected pages.");
  } finally {await b.close()}
})().catch(err=>{console.error(err); process.exitCode=1;});
