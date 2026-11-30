// Real unpacked-extension verification: CSP, SVG parts, gestures, visibility and reduced motion.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, readdir, mkdir, writeFile, rm } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve } from 'node:path';

const extension = resolve(import.meta.dirname, '..');
const profile = await mkdtemp(join(tmpdir(), 'Tally-mascot-test-'));
const cache = join(process.env.LOCALAPPDATA ?? '', 'ms-playwright');
const installed = await readdir(cache).catch(() => []);
const chromePath = process.env.CHROME_PATH ?? installed.filter(name => /^chromium-\d+$/.test(name))
  .map(name => join(cache, name, 'chrome-win64', 'chrome.exe')).find(existsSync);
assert.ok(chromePath, 'Chrome for Testing or CHROME_PATH is required');
const chrome = spawn(chromePath, ['--headless=new', '--disable-gpu', '--no-first-run',
  '--remote-debugging-port=0', `--user-data-dir=${profile}`,
  `--disable-extensions-except=${extension}`, `--load-extension=${extension}`, 'about:blank'],
  { windowsHide: true, stdio: 'ignore' });
const waitFor = async (read, message) => {
  const until = Date.now() + 20_000;
  while (Date.now() < until) {
    try { const result = await read(); if (result) return result; } catch { /* startup */ }
    await new Promise(done => setTimeout(done, 100));
  }
  throw new Error(message ?? 'Browser assertion timed out');
};
let socket;
try {
  const port = await waitFor(async () => Number((await readFile(join(profile, 'DevToolsActivePort'), 'utf8')).split('\n')[0]));
  const base = `http://127.0.0.1:${port}`;
  const extensionId = await waitFor(async () => (await fetch(`${base}/json`).then(r => r.json()))
    .find(target => target.url.endsWith('/src/service-worker.js'))?.url.split('/')[2]);
  const target = await fetch(`${base}/json/new?about:blank`, { method: 'PUT' }).then(r => r.json());
  socket = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((done, reject) => { socket.addEventListener('open', done, { once:true }); socket.addEventListener('error', reject, { once:true }); });
  let nextId = 0;
  const pending = new Map();
  const errors = [];
  socket.addEventListener('message', event => {
    const message = JSON.parse(event.data);
    if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails.text);
    if (!message.id) return;
    const request = pending.get(message.id);
    pending.delete(message.id);
    if (message.error) request.reject(new Error(message.error.message)); else request.resolve(message.result);
  });
  const cdp = (method, params = {}) => new Promise((done, reject) => {
    const id = ++nextId; pending.set(id, { resolve:done, reject }); socket.send(JSON.stringify({id,method,params}));
  });
  const evaluate = async expression => {
    const result = await cdp('Runtime.evaluate', { expression, returnByValue:true, awaitPromise:true });
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.text);
    return result.result.value;
  };
  await cdp('Page.enable'); await cdp('Runtime.enable'); await cdp('Page.bringToFront');
  await cdp('Emulation.setDeviceMetricsOverride', { width:1280,height:900,deviceScaleFactor:1,mobile:false });
  await cdp('Page.navigate', { url:`chrome-extension://${extensionId}/blocked.html` });
  await waitFor(() => evaluate('Boolean(document.querySelector("#tally-companion svg"))'), 'SVG puppet did not mount under extension CSP');
  const svg = 'document.querySelector("#tally-companion svg")';
  assert.equal(await evaluate(`${svg}.dataset.mood`), 'curious');
  const before = await evaluate(`getComputedStyle(${svg}.querySelector('.near-fin')).transform`);
  await new Promise(done => setTimeout(done, 340));
  assert.notEqual(await evaluate(`getComputedStyle(${svg}.querySelector('.near-fin')).transform`), before, 'Flippers must move independently');
  await waitFor(() => evaluate(`!${svg}.dataset.reaction`), 'Entrance must finish before a greeting');
  await evaluate('document.querySelector("#tally-companion").focus()');
  await cdp('Input.dispatchKeyEvent', { type:'rawKeyDown',key:'Enter',code:'Enter',windowsVirtualKeyCode:13,nativeVirtualKeyCode:13 });
  await cdp('Input.dispatchKeyEvent', { type:'char',text:'\r',unmodifiedText:'\r',key:'Enter',code:'Enter',windowsVirtualKeyCode:13 });
  await cdp('Input.dispatchKeyEvent', { type:'keyUp',key:'Enter',code:'Enter',windowsVirtualKeyCode:13 });
  assert.equal(await evaluate(`${svg}.dataset.reaction`), 'wave', `Keyboard greeting must wave; active=${await evaluate('document.activeElement?.id')}`);
  await waitFor(() => evaluate(`!${svg}.dataset.reaction`), 'Greeting must return to the current pose');
  await evaluate(`chrome.storage.local.set({lastValidSnapshot:{activeStudySession:{id:'mascot-smoke-session',taskName:'Read the next chapter',startedAt:new Date(Date.now()-60000).toISOString(),endsAt:new Date(Date.now()+1200000).toISOString()}}})`);
  await cdp('Page.reload');
  await waitFor(() => evaluate(`${svg}?.dataset.mood==='focused'`), 'A real active session must produce the focused pose');
  assert.notEqual(await evaluate(`getComputedStyle(${svg}.querySelector('.study-book')).display`), 'none');
  await waitFor(() => evaluate(`!${svg}.dataset.reaction`));
  // The foreground mascot is independent of the chosen background scene.
  await evaluate(`const variant=document.querySelector('#blocked-variant');variant.value='water';variant.dispatchEvent(new Event('change'));`);
  assert.equal(await evaluate('document.querySelector("#blocked-scene").getAttribute("src")'), 'water-puddle.html');
  assert.equal(await evaluate('Boolean(document.querySelector("#tally-companion svg"))'), true);
  // Actual viewport exclusion triggers IntersectionObserver and stops all local animation.
  await evaluate('document.querySelector("#tally-companion").style.transform="translateX(-4000px)"');
  await waitFor(() => evaluate(`${svg}.dataset.paused === 'true'`));
  await evaluate('document.querySelector("#tally-companion").style.transform=""');
  await waitFor(() => evaluate(`${svg}.dataset.paused === 'false'`));
  await cdp('Emulation.setEmulatedMedia', { features:[{name:'prefers-reduced-motion',value:'reduce'}] });
  assert.equal(await evaluate(`Array.from(${svg}.querySelectorAll('*')).every(el=>getComputedStyle(el).animationName==='none')`), true);
  await evaluate('document.querySelector("#tally-companion").click()');
  assert.equal(await evaluate(`${svg}.dataset.reaction`), 'wave', 'Reduced motion must preserve expressive acknowledgment');
  await waitFor(() => evaluate(`!${svg}.dataset.reaction`));
  await cdp('Emulation.setEmulatedMedia', { features:[] });
  await evaluate('document.activeElement?.blur()');
  if (process.env.SCREENSHOT_DIR) {
    await mkdir(process.env.SCREENSHOT_DIR, { recursive:true });
    for (const [name,width,height] of [['chrome-desktop',1280,900],['chrome-mobile',390,844]]) {
      await cdp('Emulation.setDeviceMetricsOverride', { width,height,deviceScaleFactor:1,mobile:false });
      await new Promise(done => setTimeout(done, 250));
      const shot = await cdp('Page.captureScreenshot', { format:'png' });
      await writeFile(join(process.env.SCREENSHOT_DIR, `${name}.png`), Buffer.from(shot.data,'base64'));
    }
  }
  assert.deepEqual(errors, [], 'No runtime exceptions');
  console.log('PASS: extension SVG, independent flippers, keyboard greeting, finite reaction, both backgrounds, offscreen pause, reduced motion, responsive captures');
} finally {
  socket?.close(); chrome.kill();
  if(chrome.exitCode===null) await new Promise(done => chrome.once('exit',done));
  await rm(profile,{recursive:true,force:true}).catch(()=>{});
}
