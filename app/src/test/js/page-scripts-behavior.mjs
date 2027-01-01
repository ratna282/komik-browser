// Menjalankan skrip DOM nyata dari PageScripts terhadap jsdom.
// Dipanggil oleh PageScriptsBehaviorTest dengan path JSON berisi skrip hasil generator Kotlin.
import fs from 'node:fs';
import { JSDOM } from 'jsdom';

const payload = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
const S = payload.scripts;

function dom(html, url = 'https://s.test/ch1') {
  return new JSDOM(`<!DOCTYPE html><html><head><title>Judul awal</title></head><body>${html}</body></html>`, {
    url,
    runScripts: 'outside-only',
    pretendToBeVisual: true,
  });
}

function run(window, script) {
  const raw = window.eval(script);
  try {
    return JSON.parse(raw);
  } catch (e) {
    throw new Error(`script did not return JSON: ${raw}`);
  }
}

function texts(result) {
  return result.newBlocks.map((b) => b.text);
}

function assert(cond, msg) {
  if (!cond) throw new Error(msg);
}

const cases = [];
function test(name, fn) {
  cases.push([name, fn]);
}

test('dirty replacement wraps new chapter text under a fresh id', () => {
  const { window } = dom('<article><p id="c">Chapter one text</p></article>');
  let r = run(window, S.scanResetAuto);
  assert(texts(r).join('|') === 'Chapter one text', `initial blocks ${JSON.stringify(r)}`);
  run(window, S.apply);
  const span = window.document.querySelector('[data-kb-tr]');
  assert(span.textContent.startsWith('T'), `not translated: ${span.textContent}`);
  span.textContent = 'Chapter two text';
  r = run(window, S.scanIncrAuto);
  assert(r.stats.dirty === 1, `dirty should be 1: ${JSON.stringify(r.stats)}`);
  assert(texts(r).join('|') === 'Chapter two text', `new block should be chapter two: ${JSON.stringify(r.newBlocks)}`);
  const fresh = window.document.querySelector('[data-kb-tr="1"]');
  assert(fresh && fresh.textContent === 'Chapter two text', 'fresh wrapper missing/old text');
  assert(!window.document.querySelector('[data-kb-tr="0"]'), 'stale wrapper still present');
  run(window, S.apply);
  r = run(window, S.scanIncrAuto);
  assert(r.stats.replaced === 0 && r.newBlocks.length === 0, `retired id leaked into replaced: ${JSON.stringify(r)}`);
});

test('pending wrapper overwritten by new chapter text is rewrapped, not applied with old translation', () => {
  const { window } = dom('<article><p>Queued chapter text</p></article>');
  run(window, S.scanResetAuto);
  const span = window.document.querySelector('[data-kb-tr]');
  assert(span.getAttribute('data-kb-tr-state') === 'pending', 'expected pending state');
  span.textContent = 'Fresh chapter text';
  const r = run(window, S.scanIncrAuto);
  assert(r.stats.dirty === 1, `pending dirty not detected: ${JSON.stringify(r.stats)}`);
  assert(r.newBlocks.length === 1 && r.newBlocks[0].text === 'Fresh chapter text' && r.newBlocks[0].id === 1,
    `pending rewrap failed: ${JSON.stringify(r.newBlocks)}`);
  run(window, S.apply);
  const fresh = window.document.querySelector('[data-kb-tr="1"]');
  assert(fresh && fresh.textContent === 'T1', `fresh pending not applied: ${fresh && fresh.textContent}`);
});

test('applyTranslations does not consume auto-retry budget', () => {
  const { window } = dom('<p>Some original paragraph</p>');
  run(window, S.scanResetAuto);
  run(window, S.apply);
  run(window, S.apply);
  run(window, S.apply);
  const counts = window.__kbTrAutoRetryCount || {};
  assert(Object.values(counts).every((v) => v === 0), `retry counts bumped by apply: ${JSON.stringify(counts)}`);
});

test('dirty auto retry capped at two per normalized text and manual resets', () => {
  const { window } = dom('<article><p>Original paragraph text</p></article>');
  run(window, S.scanResetAuto);
  run(window, S.apply);
  const overwrite = () => {
    const sp = window.document.querySelector('[data-kb-tr]');
    sp.textContent = 'Repeated new text';
  };
  overwrite();
  let r = run(window, S.scanIncrAuto);
  assert(texts(r).join('|') === 'Repeated new text', `dirty 1 failed: ${JSON.stringify(r)}`);
  run(window, S.apply);
  overwrite();
  r = run(window, S.scanIncrAuto);
  assert(texts(r).join('|') === 'Repeated new text', `dirty 2 failed: ${JSON.stringify(r)}`);
  run(window, S.apply);
  overwrite();
  r = run(window, S.scanIncrAuto);
  assert(r.newBlocks.length === 0 && r.stats.limitReached === 1, `dirty 3 should hit guard: ${JSON.stringify(r)}`);
  r = run(window, S.scanIncrManual);
  assert(texts(r).join('|') === 'Repeated new text', `manual should reset guard: ${JSON.stringify(r)}`);
});

test('incremental scan does not retranslate attributes and restore keeps originals', () => {
  const { window } = dom('<input id="q" placeholder="Search stories"><article><p>Body text here</p></article>');
  let r = run(window, S.scanResetAttrs);
  assert(texts(r).includes('Search stories'), `attr missing: ${JSON.stringify(r.newBlocks)}`);
  run(window, S.apply);
  const input = window.document.getElementById('q');
  assert(input.getAttribute('placeholder') === 'T1', `attr not applied: ${input.getAttribute('placeholder')}`);
  r = run(window, S.scanIncrAttrs);
  assert(r.newBlocks.length === 0, `attrs retranslated: ${JSON.stringify(r.newBlocks)}`);
  assert(input.getAttribute('placeholder') === 'T1', 'placeholder was overwritten by rescan');
  assert(r.stats.replaced === 0, `attr counted as replaced: ${JSON.stringify(r.stats)}`);
  run(window, S.restore);
  assert(input.getAttribute('placeholder') === 'Search stories', `restore lost original: ${input.getAttribute('placeholder')}`);
});

test('chrome excluded on auto scan, included manually, ticker and display:none always excluded', () => {
  const html = `
    <article><p>Body chapter text</p>
      <p id="clock">12:30</p><p id="rel">5 menit lalu</p><p id="cnt">1,2 rb</p>
      <p style="display:none">Hidden display text</p>
      <p style="opacity:0">Invisible opacity text</p>
    </article>
    <footer><p>Footer text here</p></footer>
    <nav><a href="#">Navigation link text</a></nav>`;
  const { window } = dom(html);
  let r = run(window, S.scanResetAuto);
  const got = texts(r);
  assert(got.includes('Body chapter text'), `body missing: ${JSON.stringify(got)}`);
  assert(got.includes('Invisible opacity text'), `opacity text missing: ${JSON.stringify(got)}`);
  assert(!got.some((t) => /Footer|Navigation|12:30|menit lalu|1,2 rb|Hidden display/.test(t)), `excluded leaked: ${JSON.stringify(got)}`);
  assert(r.stats.excludedChrome >= 2, `chrome stat missing: ${JSON.stringify(r.stats)}`);
  assert(r.stats.skipped.nonText >= 3, `ticker skipped stat missing: ${JSON.stringify(r.stats)}`);
  const { window: w2 } = dom(html);
  const m = run(w2, S.scanResetManual);
  const manualGot = texts(m);
  assert(manualGot.includes('Footer text here'), `manual should include chrome: ${JSON.stringify(manualGot)}`);
  assert(manualGot.includes('Navigation link text'), `manual should include nav: ${JSON.stringify(manualGot)}`);
  assert(!manualGot.some((t) => /12:30|menit lalu|1,2 rb|Hidden display/.test(t)), `manual ticker/hidden leaked: ${JSON.stringify(manualGot)}`);
});

test('duplicate late text gets applied translation or pending id, never done with source only', () => {
  const { window } = dom('<article id="a"><p>Halo dunia</p></article>');
  run(window, S.scanResetAuto);
  run(window, S.apply);
  const p = window.document.createElement('p');
  p.textContent = 'Halo dunia';
  window.document.getElementById('a').appendChild(p);
  let r = run(window, S.scanIncrAuto);
  assert(r.newBlocks.length === 0, `duplicate should not add block: ${JSON.stringify(r.newBlocks)}`);
  const spans = window.document.querySelectorAll('[data-kb-tr]');
  assert(spans.length === 2, `expected 2 wrappers, got ${spans.length}`);
  assert(spans[1].getAttribute('data-kb-tr-state') === 'done' && spans[1].textContent === 'T0', `duplicate not translated: ${spans[1].outerHTML}`);
  assert(r.stats.replaced === 0, `duplicate wrapper counted replaced: ${JSON.stringify(r.stats)}`);
});

test('progressive append adds only new blocks and keeps applied state', () => {
  const { window } = dom('<article id="a"><p>First chapter text</p></article>');
  let r = run(window, S.scanResetAuto);
  assert(r.newBlocks.length === 1, `initial ${JSON.stringify(r)}`);
  run(window, S.apply);
  const p = window.document.createElement('p');
  p.textContent = 'Late arriving paragraph';
  window.document.getElementById('a').appendChild(p);
  r = run(window, S.scanIncrAuto);
  assert(r.newBlocks.length === 1 && r.newBlocks[0].id === 1, `append ${JSON.stringify(r)}`);
  assert(r.newBlocks[0].text === 'Late arriving paragraph', 'wrong appended text');
  assert(r.stats.replaced === 0, `applied text counted replaced: ${JSON.stringify(r.stats)}`);
  run(window, S.apply);
  const spans = [...window.document.querySelectorAll('[data-kb-tr]')];
  assert(spans.every((s) => s.textContent.startsWith('T')), 'both blocks should be translated');
});

test('content swap detection counts only genuinely missing applied ids', () => {
  const { window } = dom('<article id="x"><p>Alpha text</p><p>Beta text</p><p>Gamma text</p><p>Delta text</p></article>');
  run(window, S.scanResetAttrs);
  run(window, S.apply);
  let r = run(window, S.scanIncrAttrs);
  assert(r.stats.replaced === 0, `clean page reported replaced: ${JSON.stringify(r.stats)}`);
  window.document.getElementById('x').innerHTML = '<p>Omega text</p><p>Sigma text</p><p>Tau text</p><p>Phi text</p>';
  r = run(window, S.scanIncrAttrs);
  assert(r.stats.appliedTotal >= 4, `appliedTotal ${r.stats.appliedTotal}`);
  assert(r.stats.replaced >= 4, `replaced ${r.stats.replaced}`);
});

test('restore returns original text and resets all scan state', () => {
  const { window } = dom('<article><p>Original text here</p></article>');
  run(window, S.scanResetAuto);
  run(window, S.apply);
  run(window, S.restore);
  const art = window.document.querySelector('article');
  assert(art.textContent === 'Original text here', `restore wrong: ${art.innerHTML}`);
  assert(window.document.querySelectorAll('[data-kb-tr]').length === 0, 'wrapper left behind');
  const r = run(window, S.scanResetAuto);
  assert(r.newBlocks.length === 1 && r.newBlocks[0].id === 0, `reset state broken: ${JSON.stringify(r)}`);
});

let failed = 0;
for (const [name, fn] of cases) {
  try {
    fn();
    console.log(`ok - ${name}`);
  } catch (e) {
    failed++;
    console.error(`FAIL - ${name}: ${e.message}`);
  }
}
if (failed > 0) process.exit(1);
