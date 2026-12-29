"use strict";
// Optional Playwright smoke test. All requests are fulfilled from local fixtures.
// The only mock is Gecko's native messaging delegate. Browser canvas/CORS are real.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const { chromium } = require("playwright");
const fixture = path.join(__dirname, "fixtures/chapitre");
const extension = path.join(__dirname, "../app/src/main/assets/chapter-discovery/discovery.js");

async function scenario(browser, mode) {
  const page = await browser.newPage();
  await page.clock.install({time:new Date("2026-01-01T00:00:00Z")});
  await page.clock.pauseAt(new Date("2026-01-01T01:00:00Z"));
  const messages = [];
  await page.route("**/*", route => {
    const name = new URL(route.request().url()).pathname.slice(1);
    if (!["index.html", "page-1.png", "page-2.png"].includes(name)) return route.abort();
    return route.fulfill({ path: path.join(fixture, name) });
  });
  let initial, done;
  const firstScan = new Promise(resolve => initial = resolve);
  const completed = new Promise(resolve => done = resolve);
  await page.exposeFunction("receive", (app, message) => {
    assert.equal(app, "mangavoice");
    messages.push(message);
    initial();
    if (["capture-end-v1", "capture-error-v1"].includes(message.type)) done();
    if (process.env.DEBUG_MESSAGES) console.log(mode, message.type, message.readiness);
    if (message.readiness === "ready") {
      return { capture: "test", count: 2, revision: message.revision };
    }
    return true;
  });
  await page.goto("https://lecture.test/index.html");
  await page.evaluate(async mode => {
    const [first, second] = document.images;
    if (mode === "cors") second.src = "https://autre.test/page-2.png";
    if (mode === "duplicate") second.src = first.src;
    await second.decode();
    window.browser = { runtime: { async sendNativeMessage(app, message) {
      const ack = await window.receive(app, message);
      if (message.type === "capture-page-v1" && message.index === 2 && mode === "mutation") {
        const pending = document.createElement("img");
        pending.setAttribute("data-src", "/page-3.png");
        document.body.append(pending);
      }
      return ack;
    }}};
  }, mode);
  await page.addScriptTag({ path: extension });
  await page.clock.runFor(550);
  await firstScan;
  if (mode !== "duplicate") {
    await page.clock.runFor(3050);
    await completed;
  }
  const pages = messages.filter(message => message.type === "capture-page-v1");
  if (mode === "duplicate") {
    assert.equal(pages.length, 0);
    assert.equal(messages.at(-1).duplicates, 1);
  } else {
    assert.equal(messages[0].readiness, "unstable");
    assert.equal(messages.at(-1).type, mode === "ok" ? "capture-end-v1" : "capture-error-v1");
    assert.deepEqual(pages.map(page => page.index), mode === "cors" ? [1] : [1, 2]);
    for (const captured of pages) {
      const jpeg = Buffer.from(captured.jpeg, "base64");
      assert.equal(jpeg.readUInt16BE(0), 0xffd8);
      assert.equal(jpeg.readUInt16BE(jpeg.length - 2), 0xffd9);
      if (mode === "ok" && process.env.CAPTURE_DIR) {
        fs.writeFileSync(path.join(process.env.CAPTURE_DIR, captured.index + ".jpg"), jpeg);
      }
    }
  }
  console.log("Chapter discovery in Chromium:", mode, "OK");
  await page.close();
}

async function assisted(browser,mode) {
  const page=await browser.newPage({viewport:{width:600,height:720}});
  const token="cf034d6d-32bd-4c80-a591-dacd53016ac7";
  const log=[];
  const total=mode==="visible"?15:2;
  const order=mode==="selected"?2:0;
  try {
    await page.route("**/*",route=>{
      const p=new URL(route.request().url()).pathname;
      if(p==="/") {
        const imgs=Array.from({length:total},(_,i)=>
          '<img width="600" height="800" src="'+(i===0&&mode==="cors"?"https://autre.test":"")+
          '/one.png?i='+i+'">').join("");
        return route.fulfill({contentType:"text/html",body:
          '<!doctype html><style>body{margin:0}img{display:block}</style>'+imgs+
          '<img width="8" height="8" data-src="/missing.png">'});
      }
      if(p==="/one.png") return route.fulfill({path:path.join(fixture,"page-1.png")});
      return route.abort();
    });
    await page.goto("https://lecture.test/");
    await page.exposeFunction("receive",(app,m)=>{
      assert.equal(app,"mangavoice");
      log.push(m);
      if(log.length===1 && m.type==="chapter-candidates-v1")
        return {zone:token,order,revision:m.revision,scrollId:m.scrollId};
      return true;
    });
    await page.evaluate(async mode=>{
      await Promise.all([...document.images].slice(0,-1).map(img=>img.decode()));
      window.browser={runtime:{async sendNativeMessage(app,m){
        const ack=await window.receive(app,m);
        if(m.type==="zone-start-v1"&&mode==="mutation")document.images[0].remove();
        if(["zone-end-v1","zone-error-v1"].includes(m.type))window.done=true;
        return ack;
      }}};
    },mode);
    await page.addScriptTag({path:extension});
    await page.waitForFunction(()=>window.done===true,null,{timeout:15000});
    assert.equal(log[0].unresolved,1);
    assert.equal(log[0].readiness,"unresolved");
    assert.equal(log[0].pages.length,total);
    assert.ok(log[0].pages.every(p=>p.loaded));
    assert.ok(!log.some(m=>m.type.startsWith("capture-")));
    const z=log.filter(m=>m.type.startsWith("zone-"));
    assert.ok(z.every(m=>m.token===token));
    assert.equal(z[0].type,"zone-start-v1");
    assert.equal(z[0].order,order||1);
    if(mode==="cors"||mode==="mutation") {
      assert.equal(z.at(-1).type,"zone-error-v1");
      assert.equal(z.at(-1).reason,mode==="cors"?"cors":"changed");
      assert.equal(z.length,2);
    } else {
      assert.equal(z.at(-1).type,"zone-end-v1");
      const {sx,sy,sw,sh,width,height,iw,ih}=z[0];
      assert.deepEqual([sx,sy,sw,sh],[0,0,iw,order?ih:Math.round(ih*.9)]);
      assert.ok(width*height<=2350000 && width>0 && height>0);
      const parts=z.slice(1,-1);
      assert.ok(parts.length>0);
      assert.equal(z.at(-1).chunks,parts.length);
      parts.forEach((p,i)=>{
        assert.equal(p.type,"zone-chunk-v1");
        assert.equal(p.number,i);
        assert.ok(p.data.length<=98304);
      });
      const jpeg=Buffer.from(parts.map(p=>p.data).join(""),"base64");
      assert.equal(jpeg.readUInt16BE(0),0xffd8);
      assert.equal(jpeg.readUInt16BE(jpeg.length-2),0xffd9);
    }
    console.log("Assisted crop in Chromium:",mode,"OK");
  } finally { await page.close(); }
}

(async () => {
  const browser = await chromium.launch({executablePath: process.env.CHROMIUM});
  try {
    for(const mode of ["visible","selected","cors","mutation"])await assisted(browser,mode);
    await Promise.race([
      Promise.all(["ok","duplicate","cors","mutation"].map(mode => scenario(browser, mode))),
      new Promise((_, reject) => setTimeout(() => reject(Error("Fixture timed out")), 30000).unref())
    ]);
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
