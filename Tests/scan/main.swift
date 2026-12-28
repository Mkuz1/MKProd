// Reading receipts and quotations, and comparing quotes. Run by .github/workflows/native-check.yml:
//   swiftc Sources/MKProd/ScanParser.swift Sources/MKProd/QuoteComparison.swift Tests/scan/main.swift -o /tmp/scan-tests && /tmp/scan-tests
import Foundation

/// The app's own type lives with the rest of the finance models; the comparison needs only this much of it.
struct OrderLine: Identifiable, Codable, Hashable {
    var id = UUID()
    var name: String
    var qty: Double = 1
    var unitPrice: Double = 0
}

var failures = 0
func expect<T: Equatable>(_ got: T, _ want: T, _ what: String) {
    if got == want { print("ok   \(what)") } else { failures += 1; print("FAIL \(what): got \(got), want \(want)") }
}
func day(_ y: Int, _ m: Int, _ d: Int) -> Date { Calendar(identifier: .gregorian).date(from: DateComponents(year: y, month: m, day: d, hour: 12))! }
typealias Item = ScannedDocument.Item

// A quotation with every column.
let quote = ScanParser.parse([
    ["Oasis Irrigation Trading LLC"], ["P.O. Box 4411, Dubai", "Tel: 04 555 0100"], ["QUOTATION"], ["Quotation No: Q-2041", "Date: 14/12/2026"], ["sales@oasis.example"],
    ["Item", "Description", "Qty", "Unit price", "Total"], ["1", "Drip hose, 100 m", "24", "185.00", "4,440.00"], ["2", "Pressure regulator", "6 pcs", "240.00", "1,440.00"],
    ["Subtotal", "5,880.00"], ["VAT 5%", "294.00"], ["Grand total", "AED 6,174.00"], ["Delivery: 10 working days"],
])
expect(quote.isQuote, true, "quote: recognised")
expect(quote.supplier, "Oasis Irrigation Trading LLC", "quote: supplier")
expect(quote.email, "sales@oasis.example", "quote: email")
expect(quote.number, "Q-2041", "quote: number")
expect(quote.date, day(2026, 12, 14), "quote: date")
expect(quote.items, [Item(name: "Drip hose, 100 m", qty: 24, unitPrice: 185), Item(name: "Pressure regulator", qty: 6, unitPrice: 240)], "quote: items")
expect(quote.total, 6174, "quote: grand total, not subtotal")
expect(quote.deliveryDays, "10", "quote: delivery")

// A shop receipt: one amount per line, "2 x 5.25", cash and change.
let receipt = ScanParser.parse([
    ["CITY STATIONERY"], ["TAX INVOICE"], ["TRN 100234567800003"], ["28-Dec-2026 14:22"], ["A4 paper box", "89.00"], ["Marker pens 2 x 5.25", "10.50"], ["Stapler", "AED 24.00"],
    ["TOTAL", "123.50"], ["CASH", "150.00"], ["CHANGE", "26.50"],
])
expect(receipt.isQuote, false, "receipt: not a quote")
expect(receipt.supplier, "CITY STATIONERY", "receipt: supplier")
expect(receipt.date, day(2026, 12, 28), "receipt: date")
expect(receipt.items, [Item(name: "A4 paper box", qty: 1, unitPrice: 89), Item(name: "Marker pens", qty: 2, unitPrice: 5.25), Item(name: "Stapler", qty: 1, unitPrice: 24)], "receipt: items")
expect(receipt.total, 123.5, "receipt: total")

// Two numbers per line: line totals here, unit prices there. The document's total tells which.
expect(ScanParser.parse([["Gloves", "10", "50.00"], ["Masks", "4", "20.00"], ["Total", "70.00"]]).items.map(\.unitPrice), [5, 5], "two columns: line totals")
expect(ScanParser.parse([["Gloves", "10", "50.00"], ["Masks", "4", "20.00"], ["Total", "580.00"]]).items.map(\.unitPrice), [50, 20], "two columns: unit prices")

// Arabic, with Arabic digits.
let arabic = ScanParser.parse([["مؤسسة الواحة للتجارة"], ["عرض سعر"], ["ورق طباعة", "١٠", "١٨٫٥٠", "١٨٥٫٠٠"], ["الإجمالي", "١٨٥٫٠٠"]])
expect(arabic.isQuote, true, "Arabic: quote")
expect(arabic.supplier, "مؤسسة الواحة للتجارة", "Arabic: supplier")
expect(arabic.items, [Item(name: "ورق طباعة", qty: 10, unitPrice: 18.5)], "Arabic: items")
expect(arabic.total, 185, "Arabic: total")

expect(ScanParser.number("1.234,50"), 1234.5, "decimal comma")
expect(ScanParser.number("1,234"), 1234, "thousands")
expect(ScanParser.number("AED12.00"), 12, "currency in front")
expect(ScanParser.number("5%"), nil, "a percentage is not an amount")
expect(ScanParser.parse([["hello"], ["world"]]).items.isEmpty, true, "nothing to read")

// Comparison: the website's rules.
let items = [OrderLine(name: "Drip hose 100 m", qty: 2), OrderLine(name: "Regulator, pressure", qty: 1)]
func q(_ s: String, _ a: Double, _ b: Double?) -> SupplierQuote { SupplierQuote(supplier: s, prices: b.map { [items[0].id: a, items[1].id: $0] } ?? [items[0].id: a]) }
let ranked = QuoteComparison.rank([q("A", 100, 50), q("B", 90, 40), q("C", 1, nil), q("D", 120, 60), q(" ", 1, 1)], items: items)
expect(ranked.map(\.quote.supplier), ["B", "A", "D", "C"], "ranking: cheapest first, incomplete last, no name left out")
expect(ranked.map(\.rank), [1, 2, 3, 4], "ranking: L1…L4")
expect(QuoteComparison.savings(ranked).vsNext, 30, "saving against L2")
expect(QuoteComparison.savings(ranked).vsHighest, 80, "saving against the highest")
let summary = QuoteComparison.summary(ranked) { "AED \(Int($0))" }
expect(summary.components(separatedBy: "\n")[1], "L1 B: AED 220", "summary")
let once = QuoteComparison.notes("Urgent", adding: summary)
expect(QuoteComparison.notes(once, adding: summary), once, "a second comparison replaces the first in the notes")
let read = QuoteComparison.prices(from: quote, for: items)
expect(read[items[0].id], 185, "scanned quote: price by name")
expect(read[items[1].id], 240, "scanned quote: words in another order")

print(failures == 0 ? "All passed" : "\(failures) failed")
exit(failures == 0 ? 0 : 1)
