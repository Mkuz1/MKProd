const { chromium } = require('playwright');
exports.session = async (vp, dpr) => {
  const b = await chromium.launch(); const ctx = await b.newContext({ viewport: vp, deviceScaleFactor: dpr, isMobile: vp.width < 800, hasTouch: vp.width < 1100 });
  await ctx.addInitScript({ path: '/home/claude/MKProd/store/winstore/raw/seed.js' });
  const p = await ctx.newPage();
  await p.goto('http://localhost:8787/'); await p.waitForTimeout(2500);
  const ins = p.locator('input');
  await ins.nth(0).fill('sara@greenvalley.example'); await ins.nth(1).fill('GreenValley-2026!');
  await p.getByRole('button',{name:'Sign in',exact:true}).last().click(); await p.waitForTimeout(7000);
  let t = await p.locator('body').innerText();
  if (t.includes('Choose a workspace')) {
    const ws = p.getByRole('button', { name: /Green Valley Farms/ });
    if (await ws.count()) await ws.first().click();
    else { await p.locator('input').first().fill('Green Valley Farms'); await p.getByRole('button', { name: /Create/ }).first().click(); }
    await p.waitForTimeout(7000);
  }
  return { b, p };
};
