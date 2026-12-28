import Foundation

/// What was read from a photographed receipt, invoice or quotation. Everything is a suggestion the
/// person checks in the order form before saving.
struct ScannedDocument: Equatable {
    struct Item: Equatable {
        var name: String
        var qty: Double
        var unitPrice: Double
        var total: Double { qty * unitPrice }
    }
    var isQuote = false
    var supplier = ""
    var email = ""
    var number = ""
    var date: Date?
    var items: [Item] = []
    var total: Double?
    var deliveryDays = ""

    var isEmpty: Bool { items.isEmpty && total == nil && supplier.isEmpty }
}

/// Turns the rows of text on a page (top to bottom, each row's pieces left to right) into a document.
enum ScanParser {
    static func parse(_ rawRows: [[String]]) -> ScannedDocument {
        let rows = rawRows.map { latinDigits($0.joined(separator: " ")).trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
        var d = ScannedDocument()
        d.isQuote = rows.contains { has($0, ["quotation", "quote", "proforma", "devis", "عرض سعر", "عرض أسعار"]) }
        d.supplier = supplier(rows)
        d.email = rows.lazy.compactMap { match(#"[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}"#, $0)?.first }.first ?? ""
        d.number = rows.lazy.compactMap(documentNumber).first ?? ""
        d.date = rows.lazy.compactMap(date).first
        let days = #"(\d{1,3})\s*(?:-\s*\d+\s*)?(?:working |business |calendar )?(?:days?|jours|يوم|أيام)"#
        for row in rows where has(row, ["deliver", "lead time", "livraison", "توريد", "تسليم"]) {
            if let m = match(days, row), m.count > 1 { d.deliveryDays = String(m[1]); break }
        }

        var subtotal: Double?, best = 0
        var lines: [Line] = []
        for row in rows {
            let amounts = numbers(row)
            if let rank = totalRank(row) {
                guard let v = amounts.last, v > 0 else { continue }
                if rank == 0 { subtotal = subtotal ?? v } else if rank >= best { best = rank; d.total = v }
            } else if best == 0, subtotal == nil, let line = Line(row) {
                lines.append(line)
            }
        }
        d.items = items(lines, matching: [subtotal, d.total].compactMap { $0 })
        if d.total == nil { d.total = subtotal ?? (d.items.isEmpty ? nil : d.items.reduce(0) { $0 + $1.total }) }
        return d
    }

    // MARK: Lines

    /// A row that may list an item: some words, then one or more numbers.
    struct Line {
        var name: String
        var values: [Double]
        /// "3 x 12.50" inside the name.
        var times: (qty: Double, price: Double)?

        init?(_ row: String) {
            guard !ScanParser.has(row, ScanParser.notItems), ScanParser.date(row) == nil else { return nil }
            var tokens = row.split(separator: " ").map(String.init)
            var tail: [Double] = []
            // From the right: amounts, with currencies, units and × signs between them.
            while let t = tokens.last {
                if let v = ScanParser.number(t) { tail.insert(v, at: 0) }
                else if !ScanParser.isFiller(t) { break }
                // "6 pcs 240" counts pieces; the "box" of "A4 paper box 89" belongs to the name.
                else if ScanParser.isUnit(t), tokens.count < 2 || ScanParser.number(tokens[tokens.count - 2]) == nil { break }
                tokens.removeLast()
            }
            guard !tail.isEmpty else { return nil }
            // A line number in front ("1 Drip hose …").
            if tokens.count > 1, let first = tokens.first, let n = Int(first.trimmingCharacters(in: CharacterSet(charactersIn: ".)"))), n < 200 { tokens.removeFirst() }
            var text = tokens.joined(separator: " ")
            if let m = ScanParser.match(#"(\d+(?:\.\d+)?)\s*[x×@*]\s*(\d[\d.,]*)"#, text), let q = Double(m[1]), let p = ScanParser.number(m[2]), q > 0 {
                times = (q, p)
                text = text.replacingOccurrences(of: m[0], with: "").trimmingCharacters(in: .whitespaces)
            }
            name = text.trimmingCharacters(in: CharacterSet(charactersIn: " -–:.|*"))
            values = tail
            guard name.filter(\.isLetter).count >= 3, tail.last! > 0 else { return nil }
        }

        /// Quantity and unit price. `lastIsTotal` says what the last of two numbers means when nothing else tells.
        func item(lastIsTotal: Bool) -> ScannedDocument.Item {
            if let t = times { return .init(name: name, qty: t.qty, unitPrice: t.price) }
            let last = values[values.count - 1]
            // Quantity × unit price = total, wherever they stand on the row.
            if values.count >= 3 {
                for i in values.indices.dropLast() {
                    for j in values.indices.dropLast() where j != i && values[i] > 0 && abs(values[i] * values[j] - last) <= max(0.02, last * 0.001) {
                        let (q, p) = i < j ? (values[i], values[j]) : (values[j], values[i])
                        return .init(name: name, qty: q, unitPrice: p)
                    }
                }
            }
            if values.count >= 2 {
                let q = values[values.count - 2]
                if q > 0, q <= 9999, q == q.rounded() {
                    return .init(name: name, qty: q, unitPrice: lastIsTotal ? (last / q * 100).rounded() / 100 : last)
                }
            }
            return .init(name: name, qty: 1, unitPrice: last)
        }
    }

    /// Reads "10  185.00" as a unit price or as a line total, whichever adds up to the document's own total.
    private static func items(_ lines: [Line], matching totals: [Double]) -> [ScannedDocument.Item] {
        let asTotals = lines.map { $0.item(lastIsTotal: true) }, asPrices = lines.map { $0.item(lastIsTotal: false) }
        func gap(_ items: [ScannedDocument.Item]) -> Double {
            let sum = items.reduce(0) { $0 + $1.total }
            // The total may include VAT (5 % in the UAE, up to 20 % elsewhere).
            return totals.flatMap { t in [1, 1.05, 1.15, 1.2].map { abs(sum * $0 - t) / max(t, 1) } }.min() ?? 0
        }
        return gap(asPrices) < gap(asTotals) ? asPrices : asTotals
    }

    // MARK: Fields

    /// nil: not a total row; 0: subtotal; higher numbers win over lower ones.
    private static func totalRank(_ row: String) -> Int? {
        if has(row, ["subtotal", "sub total", "sub-total", "total excl", "total before", "taxable", "total ht", "المجموع الفرعي", "قبل الضريبة"]) { return 0 }
        if has(row, ["grand total", "amount due", "total due", "total payable", "net total", "total incl", "total ttc", "net à payer", "الإجمالي", "المبلغ المستحق"]) { return 3 }
        if has(row, ["total vat", "vat total", "total tax", "total qty", "total items", "unit total", "unit price"]) || (has(row, ["qty", "description"]) && numbers(row).isEmpty) { return nil }
        if has(row, ["total", "المجموع"]) { return 2 }
        return nil
    }

    /// Rows that carry numbers but are never an item.
    fileprivate static let notItems = ["vat", "tax", "trn", "tel", "phone", "mobile", "fax", "p.o. box", "po box", "invoice no", "invoice #", "receipt no", "quotation no", "quote no",
                                       "date", "cash", "change", "card", "visa", "balance", "discount", "tendered", "paid", "iban", "account", "swift", "www", "http", "@", "page ", "valid",
                                       "deliver", "lead time", "payment", "warranty", "tva", "siret", "ضريبة", "هاتف", "تاريخ", "خصم", "نقد", "الباقي", "رقم"]

    private static let headings = ["tax invoice", "invoice", "receipt", "quotation", "quote", "proforma", "cash memo", "original", "copy", "welcome", "bill to", "to:", "attn", "date",
                                   "facture", "devis", "فاتورة", "عرض سعر", "إيصال", "www", "@", "tel", "phone", "trn"]

    private static func supplier(_ rows: [String]) -> String {
        let top = rows.prefix(8).filter { r in
            r.filter(\.isLetter).count >= 3 && r.filter(\.isNumber).count <= 3 && !has(r, headings)
        }
        let company = top.first { match(#"\b(llc|l\.l\.c|ltd|limited|inc|co|company|trading|est|fze|fzco|sarl|sal|gmbh|group|supplies|store|market)\b"#, $0) != nil || has($0, ["شركة", "مؤسسة"]) }
        return String((company ?? top.first ?? "").prefix(80))
    }

    private static func documentNumber(_ row: String) -> String? {
        guard let m = match(#"\b(?:invoice|receipt|quotation|quote|bill|ref|reference|facture|devis)\s*(?:no|number|num|n°|#)?\s*[.:#]*\s*([A-Z]{0,6}[-/]?\d[A-Z0-9\-/]{1,20})"#, row) else { return nil }
        return m[1]
    }

    fileprivate static func date(_ row: String) -> Date? {
        guard let m = match(#"\b(\d{1,4})[/.\-](\d{1,2}|[A-Z]{3,9})[/.\-](\d{2,4})\b"#, row) ?? match(#"\b(\d{1,2})\s+([A-Z]{3,9})\.?,?\s+(\d{4})\b"#, row) else { return nil }
        var day = Int(m[1]) ?? 0, year = Int(m[3]) ?? 0
        let months = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"]
        var month = Int(m[2]) ?? (months.firstIndex(of: String(m[2].lowercased().prefix(3))).map { $0 + 1 } ?? 0)
        if day > 31 { swap(&day, &year) }                  // 2026-12-28
        if month > 12, day <= 12 { swap(&day, &month) }    // 12/28/2026
        if year < 100 { year += 2000 }
        guard (1...31).contains(day), (1...12).contains(month), (2000...2100).contains(year) else { return nil }
        return Calendar(identifier: .gregorian).date(from: DateComponents(year: year, month: month, day: day, hour: 12))
    }

    // MARK: Text

    static func numbers(_ row: String) -> [Double] { row.split(separator: " ").compactMap { number(String($0)) } }

    /// "1,234.50", "1.234,50", "AED12.00", "12.00/-"; nil for anything with other letters in it, or a percentage.
    static func number(_ token: String) -> Double? {
        var s = token.lowercased()
        for c in currencies where s.hasPrefix(c) || s.hasSuffix(c) { s = s.replacingOccurrences(of: c, with: "") }
        s = s.replacingOccurrences(of: "/-", with: "").trimmingCharacters(in: CharacterSet(charactersIn: ":|=()"))
        guard s.range(of: #"^\d[\d.,]*$"#, options: .regularExpression) != nil else { return nil }
        s = s.trimmingCharacters(in: CharacterSet(charactersIn: ".,"))
        if let comma = s.lastIndex(of: ","), s.distance(from: comma, to: s.endIndex) == 3, !s[comma...].contains("."), !(s.filter { $0 == "," }.count > 1) {
            s = s.replacingOccurrences(of: ".", with: "").replacingOccurrences(of: ",", with: ".")   // decimal comma
        }
        s = s.replacingOccurrences(of: ",", with: "")
        if s.filter({ $0 == "." }).count > 1 { s = s.replacingOccurrences(of: ".", with: "") }        // 1.234.567
        return Double(s)
    }

    private static let currencies = ["aed", "usd", "eur", "gbp", "sar", "qar", "lbp", "dhs", "dh", "$", "€", "£", "د.إ", "درهم"]
    private static let units: Set<String> = ["pcs", "pc", "ea", "each", "nos", "no", "box", "boxes", "set", "sets", "unit", "units", "roll", "rolls", "bag", "bags", "x", "×", "@", "|", "-", "=", "قطعة", "حبة"]
    fileprivate static func isUnit(_ t: String) -> Bool {
        units.contains(t.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: ".,:")))
    }

    fileprivate static func isFiller(_ t: String) -> Bool {
        let s = t.lowercased().trimmingCharacters(in: CharacterSet(charactersIn: ".,:"))
        return s.isEmpty || currencies.contains(s) || units.contains(s) || s.hasSuffix("%")
    }

    /// Whole words only for short ones, so "tel" is not found in "hotel".
    fileprivate static func has(_ row: String, _ words: [String]) -> Bool {
        let r = row.lowercased()
        return words.contains { w in
            guard r.contains(w) else { return false }
            guard w.allSatisfy({ $0.isASCII && ($0.isLetter || $0 == " ") }), !["deliver"].contains(w) else { return true }
            return r.range(of: "\\b" + w + (w.count > 4 ? "" : "\\b"), options: .regularExpression) != nil
        }
    }

    fileprivate static func match(_ pattern: String, _ s: String) -> [String]? {
        guard let re = try? NSRegularExpression(pattern: pattern, options: .caseInsensitive),
              let m = re.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) else { return nil }
        return (0..<m.numberOfRanges).map { Range(m.range(at: $0), in: s).map { String(s[$0]) } ?? "" }
    }

    private static func latinDigits(_ s: String) -> String {
        String(s.map { c in
            if let v = c.wholeNumberValue, !c.isASCII, (0...9).contains(v) { return Character(String(v)) }
            return c == "٫" ? "." : c == "٬" ? "," : c
        })
    }
}
