// Prueba la trivia en línea con un anfitrión y dos jugadores, contra una copia local de Firebase
import { chromium } from 'playwright-core';
import assert from 'node:assert';
const nav = await chromium.launch({ channel: 'chrome' }), mal = [];
const abre = async (nombre, usuario) => {
  const c = await nav.newContext({ viewport: { width: 360, height: 800 } });
  await c.addInitScript(() => { window.NUBE_PRUEBA = { p: 'demo-mi-servicio', k: 'x', local: 1 }; window.Telefono = { compartir: x => window.com = x, hablar() {} }; });
  const g = await c.newPage(); g.on('pageerror', e => mal.push(nombre + ': ' + e.message));
  await g.route(/fonts\./, r => r.abort());
  await g.goto('file://' + process.cwd() + '/pantalla/index.html', { waitUntil: 'domcontentloaded' });
  await g.click('nav [data-t=lin]'); await g.click('[data-a=reg]'); await g.fill('#f-n', nombre); await g.fill('#f-u', usuario); await g.fill('#f-k', 'secreta1'); await g.click('#dk'); await g.waitForSelector('[data-a=unir]'); return g;
};
const h = await abre('Jorge', 'jorge1');
await h.click('[data-a=crear]'); await h.fill('#f-n', 'Jóvenes'); await h.selectOption('#f-c', 'José'); await h.selectOption('#f-q', '5'); await h.click('#dk'); await h.waitForSelector('.cod');
const cod = await h.innerText('.cod'); console.log('sala', cod);
const a = await abre('Ana', 'ana22'), b = await abre('Luis', 'luis33');
for (const g of [a, b]) { await g.click('[data-a=unir]'); await g.fill('#f-c', cod.toLowerCase()); await g.click('#dk'); await g.waitForSelector('.cod'); }
await h.waitForSelector('text=Jugadores: 3'); await h.click('[data-a=empieza]');
const buenas = Object.fromEntries((await h.content()).match(/^José\|.*$/gm).map(l => l.split('|')).map(l => [l[1], l[2]]));
for (let n = 1; n <= 5; n++) {
  for (const g of [h, a, b]) await g.waitForSelector(`text=Pregunta ${n} de 5`);
  await h.waitForSelector('[data-a=resp2]:not(:disabled)');
  const q = await h.innerText('#lin .box .n'), ok = buenas[q]; assert.ok(ok, q);
  const toca = async (g, bien) => { const o = g.locator('[data-a=resp2]'); for (let i = 0; i < 4; i++) if (((await o.nth(i).innerText()) === ok) === bien) return o.nth(i).click(); };
  await toca(h, n > 2); await toca(a, true); if (n === 1) await h.waitForSelector('text=Han contestado 2 de 3'); await toca(b, false);
  await b.waitForSelector('text=No era esa.'); await a.waitForSelector('text=¡Correcto!'); if (n === 3) await a.screenshot({ path: 'trivia-1.png' }); await h.click('[data-a=sigL]');
}
await a.waitForSelector('text=Tuviste 5 de 5'); await b.waitForSelector('text=Tuviste 0 de 5'); const t = await h.innerText('#lin'); console.log(t);
assert.match(t, /1\. Ana/); assert.match(t, /3\. Luis/); await h.screenshot({ path: 'trivia-2.png', fullPage: true });
// otra ronda en la misma sala, con el tiempo agotado para uno
await h.click('[data-a=otraR]'); await h.selectOption('#f-c', 'David'); await h.selectOption('#f-q', '5'); await h.selectOption('#f-s', '10'); await h.click('#dk'); await a.waitForSelector('text=Tema: David'); await h.click('[data-a=empieza]');
await a.waitForSelector('text=Pregunta 1 de 5'); await a.locator('[data-a=resp2]').first().click(); await b.waitForSelector('text=No contestaste a tiempo.', { timeout: 20000 });
// un jugador no puede mandar en la sala
const malo = await a.evaluate(async c => { const { getApp } = await import('https://www.gstatic.com/firebasejs/12.0.0/firebase-app.js'), d = await import('https://www.gstatic.com/firebasejs/12.0.0/firebase-firestore.js'), db = d.getFirestore(getApp()); const r = []; for (const f of [() => d.updateDoc(d.doc(db, 'salas', c), { est: 'fin' }), () => d.getDocs(d.collection(db, 'salas')), () => d.deleteDoc(d.doc(db, 'salas', c))]) try { await f(); r.push('pasó'); } catch (e) { r.push(e.code); } return r; }, cod);
assert.deepEqual(malo, ['permission-denied', 'permission-denied', 'permission-denied']);
await h.click('[data-a=cierra]'); await h.click('#dk'); await a.waitForSelector('text=El anfitrión cerró la sala.');
await a.reload({ waitUntil: 'domcontentloaded' }); await a.click('nav [data-t=lin]'); await a.waitForSelector('text=Hola, Ana');
assert.deepEqual(mal, []); console.log('TRIVIA BIEN'); await nav.close();
