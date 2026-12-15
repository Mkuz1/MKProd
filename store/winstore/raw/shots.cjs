const { session } = require('./lib.cjs');
(async () => {
  const dpr = Number(process.argv[2] || 1);
  const { b, p } = await session(dpr);
  if (await p.getByRole('button', { name: /Green Valley Farms/ }).count()) await p.getByRole('button', { name: /Green Valley Farms/ }).click();
  await p.waitForTimeout(5000);
  const shot = (n) => p.screenshot({ path: `/tmp/mkprod/raw/${n}.png` });
  await p.evaluate(() => { location.hash = '#/everything'; }); await p.waitForTimeout(2500); await shot('list');
  for (const tab of ['Board', 'Gantt', 'Chart', 'Workload', 'Calendar']) {
    const t = p.getByText(tab, { exact: true }).first();
    if (await t.count()) { await t.click(); await p.waitForTimeout(2500); await shot(tab.toLowerCase()); } else console.log('no tab', tab);
  }
  for (const r of ['budgets', 'orders', 'contracts', 'home']) { await p.evaluate((r) => { location.hash = '#/' + r; }, r); await p.waitForTimeout(2500); await shot(r); }
  // an order's detail
  await p.evaluate(() => { location.hash = '#/orders'; }); await p.waitForTimeout(2000);
  await p.getByText('Water recycling unit').first().click(); await p.waitForTimeout(2500); await shot('order');
  await b.close();
})();
