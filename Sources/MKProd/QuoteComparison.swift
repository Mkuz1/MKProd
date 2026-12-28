import Foundation

// Quotation comparison for a new purchase order, with the same rules as the website
// (web/src/pages/QuoteCompare.tsx): suppliers ranked L1, L2… by total, quotes with a price missing
// after the complete ones. The sheet itself is not a synced record: its summary goes into the order's notes.

struct SupplierQuote: Identifiable, Hashable {
    var id = UUID()
    var supplier = ""
    var email = ""
    /// Unit price for each order item.
    var prices: [UUID: Double] = [:]
    var deliveryDays = ""
    var notes = ""

    func total(_ items: [OrderLine]) -> Double { items.reduce(0) { $0 + $1.qty * (prices[$1.id] ?? 0) } }
    func isComplete(_ items: [OrderLine]) -> Bool { items.allSatisfy { (prices[$0.id] ?? 0) > 0 } }
}

struct RankedQuote: Identifiable, Hashable {
    var quote: SupplierQuote
    var total: Double
    var rank: Int
    var complete: Bool
    var id: UUID { quote.id }
}

enum QuoteComparison {
    static func rank(_ quotes: [SupplierQuote], items: [OrderLine]) -> [RankedQuote] {
        quotes.filter { !$0.supplier.trimmingCharacters(in: .whitespaces).isEmpty }
            .map { RankedQuote(quote: $0, total: $0.total(items), rank: 0, complete: $0.isComplete(items)) }
            .enumerated()
            .sorted { a, b in
                if a.element.complete != b.element.complete { return a.element.complete }
                return a.element.total != b.element.total ? a.element.total < b.element.total : a.offset < b.offset
            }
            .enumerated().map { i, r in var x = r.element; x.rank = i + 1; return x }
    }

    /// What the cheapest complete quote saves against the next best and against the highest.
    static func savings(_ ranked: [RankedQuote]) -> (vsNext: Double, vsHighest: Double) {
        let ok = ranked.filter(\.complete)
        guard ok.count > 1 else { return (0, 0) }
        return (ok[1].total - ok[0].total, ok[ok.count - 1].total - ok[0].total)
    }

    static func summary(_ ranked: [RankedQuote], money: (Double) -> String) -> String {
        let s = savings(ranked)
        let lines = ranked.map { r in
            "L\(r.rank) \(r.quote.supplier): \(money(r.total))\(r.complete ? "" : " (incomplete)")\(r.quote.deliveryDays.isEmpty ? "" : ", \(r.quote.deliveryDays) days")"
        }
        return "Quotation comparison (\(ranked.count) quotes)\n\(lines.joined(separator: "\n"))\nSaving vs L2: \(money(s.vsNext)) · vs highest: \(money(s.vsHighest))"
    }

    /// The order's notes with this comparison at the end, in place of an earlier one.
    static func notes(_ notes: String, adding summary: String) -> String {
        let own = notes.replacingOccurrences(of: #"\n*Quotation comparison \(\d+ quotes\)[\s\S]*$"#, with: "", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return own.isEmpty ? summary : own + "\n\n" + summary
    }

    /// Puts a scanned quote's prices on the order's items: by name, or line by line when both list the same number.
    static func prices(from scan: ScannedDocument, for items: [OrderLine]) -> [UUID: Double] {
        func words(_ s: String) -> Set<String> {
            Set(s.lowercased().components(separatedBy: CharacterSet.alphanumerics.inverted).filter { $0.count > 1 })
        }
        var out: [UUID: Double] = [:], left = scan.items
        for it in items {
            let want = words(it.name)
            guard !want.isEmpty else { continue }
            let scored = left.enumerated().map { ($0.offset, Double(want.intersection(words($0.element.name)).count) / Double(want.count)) }
            if let best = scored.max(by: { $0.1 < $1.1 }), best.1 >= 0.5 {
                out[it.id] = left[best.0].unitPrice
                left.remove(at: best.0)
            }
        }
        if out.isEmpty, items.count == scan.items.count {
            for (it, s) in zip(items, scan.items) { out[it.id] = s.unitPrice }
        }
        return out
    }
}
