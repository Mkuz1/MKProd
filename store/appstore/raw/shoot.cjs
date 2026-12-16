const { session } = require('./lib.cjs');
const [,, name, w, h, dpr] = process.argv;
(async () => {
  const { b, p } = await session({ width: +w, height: +h }, +dpr);
  const dir = `/tmp/shots/raw-${name}`; require('fs').mkdirSync(dir, { recursive: true });
  const shot = (n) => p.screenshot({ path: `${dir}/${n}.png` });
  await shot('home');
  const go = async (r) => { await p.evaluate((r) => { location.hash = '#/' + r; }, r); await p.waitForTimeout(2500); };
  await go('everything'); await shot('list');
  for (const tab of ['Board', 'Gantt', 'Calendar', 'Chart', 'Workload']) {
    const t = p.locator(`button[title="${tab}"]`).first();
    if (await t.count()) { try { await t.click({ timeout: 4000 }); await p.waitForTimeout(2500); await shot(tab.toLowerCase()); } catch (e) { console.log('fail', tab, e.message.split('\n')[0]); } } else console.log('no tab', tab);
  }
  for (const r of ['budgets', 'orders', 'contracts', 'approvals']) { await go(r); await shot(r); }
  await go('orders');
  try { await p.getByText('Water recycling unit').first().click({ timeout: 5000 }); await p.waitForTimeout(2500); await shot('order'); } catch (e) { console.log('order fail'); }
  await go('everything');
  try { await p.getByText('Install solar panel mounts').first().click({ timeout: 5000 }); await p.waitForTimeout(2500); await shot('task'); } catch (e) { console.log('task fail'); }
  await b.close();
})();
