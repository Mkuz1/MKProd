// Quotation comparison sheet (QCS) for a new purchase order: enter each supplier's unit prices
// for the order's items, see them ranked L1, L2, … with the saving against the next best and the
// highest quote, then use the winner for the order. The sheet itself is not a synced record: the
// summary goes into the order's notes (so the Mac app and auditors see it) and can be exported to
// Excel; the saving can be recorded on the Savings page.
import { useState } from 'react';
import * as XLSX from 'xlsx';
import { Order, OrderLine, uid } from '../model';
import { useApp } from '../ui';

export interface SupplierQuote { id: string; supplier: string; email: string; prices: Record<string, number>; deliveryDays: string; notes: string }
export interface RankedQuote { quote: SupplierQuote; total: number; rank: number; complete: boolean }

export const quoteTotal = (q: SupplierQuote, items: OrderLine[]) =>
  items.reduce((a, it) => a + it.qty * (q.prices[it.id] ?? 0), 0);

/** Ranks quotes cheapest first. Quotes missing a price for any item come after the complete ones. */
export function rankQuotes(quotes: SupplierQuote[], items: OrderLine[]): RankedQuote[] {
  const rows = quotes.filter((q) => q.supplier.trim()).map((quote) => ({
    quote, total: quoteTotal(quote, items), rank: 0,
    complete: items.every((it) => (quote.prices[it.id] ?? 0) > 0),
  }));
  rows.sort((a, b) => Number(b.complete) - Number(a.complete) || a.total - b.total);
  rows.forEach((r, i) => { r.rank = i + 1; });
  return rows;
}

/** Saving of L1 against L2 and against the highest complete quote. */
export function quoteSavings(ranked: RankedQuote[]) {
  const ok = ranked.filter((r) => r.complete);
  if (ok.length < 2) return { vsL2: 0, vsHighest: 0 };
  return { vsL2: ok[1].total - ok[0].total, vsHighest: ok[ok.length - 1].total - ok[0].total };
}

export function qcsSummary(ranked: RankedQuote[], money: (n: number) => string) {
  const s = quoteSavings(ranked);
  const lines = ranked.map((r) => `L${r.rank} ${r.quote.supplier}: ${money(r.total)}${r.complete ? '' : ' (incomplete)'}${r.quote.deliveryDays ? `, ${r.quote.deliveryDays} days` : ''}`);
  return `Quotation comparison (${ranked.length} quotes)\n${lines.join('\n')}\nSaving vs L2: ${money(s.vsL2)} · vs highest: ${money(s.vsHighest)}`;
}

const emptyQuote = (): SupplierQuote => ({ id: uid(), supplier: '', email: '', prices: {}, deliveryDays: '', notes: '' });

export function QuoteCompare({ order, onUse }: {
  order: Order;
  onUse: (p: { supplier: string; supplierEmail: string; items: OrderLine[]; summary: string; saving: number }) => void;
}) {
  const { fin } = useApp();
  const items = order.items.filter((i) => i.name.trim());
  const [open, setOpen] = useState(false);
  const [quotes, setQuotes] = useState<SupplierQuote[]>(() => [emptyQuote(), emptyQuote()]);
  const upd = (i: number, p: Partial<SupplierQuote>) => setQuotes(quotes.map((q, j) => (j === i ? { ...q, ...p } : q)));
  const ranked = rankQuotes(quotes, items);
  const savings = quoteSavings(ranked);
  const rankOf = (id: string) => ranked.find((r) => r.quote.id === id);

  if (!open) return (
    <div className="row"><button className="btn" disabled={!items.length} title={items.length ? '' : 'Add the items first'} onClick={() => setOpen(true)}>⚖ Compare supplier quotes</button>
      <span className="small muted">Rank quotes L1, L2… and use the best one for this order.</span></div>
  );

  const exportXlsx = () => {
    const sheet = [
      ['Item', 'Qty', ...ranked.map((r) => `L${r.rank} ${r.quote.supplier} (unit)`)],
      ...items.map((it) => [it.name, it.qty, ...ranked.map((r) => r.quote.prices[it.id] ?? '')]),
      ['Total', '', ...ranked.map((r) => r.total)],
      ['Delivery (days)', '', ...ranked.map((r) => r.quote.deliveryDays)],
      ['Notes', '', ...ranked.map((r) => r.quote.notes)],
      [],
      ['Saving vs L2', savings.vsL2], ['Saving vs highest', savings.vsHighest],
    ];
    const wb = XLSX.utils.book_new();
    XLSX.utils.book_append_sheet(wb, XLSX.utils.aoa_to_sheet(sheet), 'QCS');
    XLSX.writeFile(wb, `qcs-${(order.title || 'order').replace(/[^\w-]+/g, '-').slice(0, 40)}.xlsx`);
  };

  const use = (r: RankedQuote) => onUse({
    supplier: r.quote.supplier.trim(), supplierEmail: r.quote.email.trim(),
    items: order.items.map((it) => (r.quote.prices[it.id] ? { ...it, unitPrice: r.quote.prices[it.id] } : it)),
    summary: qcsSummary(ranked, (n) => fin.money(n)), saving: r.rank === 1 ? savings.vsL2 : 0,
  });

  return (
    <div className="card col qcs" style={{ flexShrink: 0 }}>
      <div className="row"><h3 className="grow">Quotation comparison</h3>
        <button className="btn" disabled={!ranked.length} onClick={exportXlsx}>⬇ Excel</button>
        <button className="btn ghost" onClick={() => setOpen(false)}>Hide</button></div>
      <div style={{ overflowX: 'auto', flexShrink: 0 }}>
        <table className="t">
          <thead><tr><th>Item</th><th className="num">Qty</th>{quotes.map((q, i) => (
            <th key={q.id} style={{ minWidth: 150 }}>
              <input className="input" placeholder={`Supplier ${i + 1}`} value={q.supplier} onChange={(e) => upd(i, { supplier: e.target.value })} />
              <input className="input" placeholder="Email" value={q.email} onChange={(e) => upd(i, { email: e.target.value })} />
            </th>))}
            <th><button className="btn ghost" title="Add a supplier" onClick={() => setQuotes([...quotes, emptyQuote()])}>+</button></th></tr></thead>
          <tbody>
            {items.map((it) => (
              <tr key={it.id}><td>{it.name}</td><td className="num">{it.qty}</td>
                {quotes.map((q, i) => <td key={q.id}><input className="input" type="number" min={0} placeholder="Unit price" value={q.prices[it.id] ?? ''}
                  onChange={(e) => upd(i, { prices: { ...q.prices, [it.id]: Number(e.target.value) } })} /></td>)}<td /></tr>
            ))}
            <tr><td>Delivery (days)</td><td />{quotes.map((q, i) => <td key={q.id}><input className="input" value={q.deliveryDays} onChange={(e) => upd(i, { deliveryDays: e.target.value })} /></td>)}<td /></tr>
            <tr><td>Notes</td><td />{quotes.map((q, i) => <td key={q.id}><input className="input" value={q.notes} onChange={(e) => upd(i, { notes: e.target.value })} /></td>)}<td /></tr>
            <tr><th>Total</th><td />{quotes.map((q) => { const r = rankOf(q.id); return (
              <td key={q.id} className="num"><b>{fin.money(quoteTotal(q, items))}</b>{r && <div className={`small ${r.rank === 1 && r.complete ? 'green' : 'muted'}`}>L{r.rank}{r.complete ? '' : ' · missing prices'}</div>}</td>); })}<td /></tr>
            <tr><td /><td />{quotes.map((q, i) => { const r = rankOf(q.id); return (
              <td key={q.id}><div className="row">
                {r && <button className={`btn ${r.rank === 1 && r.complete ? 'primary' : ''}`} disabled={!r.complete} onClick={() => use(r)}>Use</button>}
                {quotes.length > 2 && <button className="btn ghost" title="Remove" onClick={() => setQuotes(quotes.filter((_, j) => j !== i))}>✕</button>}
              </div></td>); })}<td /></tr>
          </tbody>
        </table>
      </div>
      {ranked.filter((r) => r.complete).length >= 2 && <div className="small">L1 saves <b className="green">{fin.money(savings.vsL2)}</b> against L2 and <b className="green">{fin.money(savings.vsHighest)}</b> against the highest quote.</div>}
    </div>
  );
}
