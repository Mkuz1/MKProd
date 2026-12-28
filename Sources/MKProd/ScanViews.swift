import SwiftUI
import UniformTypeIdentifiers
import Vision
import PDFKit
#if os(iOS) && !targetEnvironment(macCatalyst)
import VisionKit
#endif

/// Reads receipts, invoices and quotations: with the camera on iPhone and iPad, from a picture or PDF everywhere.
/// The text is recognised on the device; neither the picture nor the text is sent or kept.
@MainActor
enum DocumentScanner {
    static var hasCamera: Bool {
        #if os(iOS) && !targetEnvironment(macCatalyst)
        VNDocumentCameraViewController.isSupported
        #else
        false
        #endif
    }

    static func scan(then: @escaping (ScannedDocument) -> Void, failed: @escaping (String) -> Void) {
        #if os(iOS) && !targetEnvironment(macCatalyst)
        let camera = VNDocumentCameraViewController()
        let d = CameraDelegate { pages in read(pages, then: then, failed: failed) } failed: { failed($0) }
        CameraDelegate.current = d
        camera.delegate = d
        Platform.present(camera)
        #endif
    }

    static func pickFile(then: @escaping (ScannedDocument) -> Void, failed: @escaping (String) -> Void) {
        Platform.pick(types: [.image, .pdf], message: "Choose a picture or PDF of a receipt, invoice or quotation.") { urls in
            guard let url = urls.first else { return }
            read(images(at: url), then: then, failed: failed)
        }
    }

    private static func images(at url: URL) -> [CGImage] {
        if let pdf = PDFDocument(url: url) {
            return (0..<min(pdf.pageCount, 10)).compactMap { pdf.page(at: $0) }.compactMap { page in
                let box = page.bounds(for: .mediaBox), scale = min(2200 / max(box.width, 1), 4)
                guard let c = CGContext(data: nil, width: Int(box.width * scale), height: Int(box.height * scale), bitsPerComponent: 8, bytesPerRow: 0,
                                        space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return nil }
                c.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
                c.fill(CGRect(x: 0, y: 0, width: c.width, height: c.height))
                c.scaleBy(x: scale, y: scale)
                page.draw(with: .mediaBox, to: c)
                return c.makeImage()
            }
        }
        // Turned upright, as the camera saved it, and small enough to read quickly.
        guard let src = CGImageSourceCreateWithURL(url as CFURL, nil),
              let img = CGImageSourceCreateThumbnailAtIndex(src, 0, [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceCreateThumbnailWithTransform: true,
                                                                    kCGImageSourceThumbnailMaxPixelSize: 3000] as CFDictionary) else { return [] }
        return [img]
    }

    private static func read(_ pages: [CGImage], then: @escaping (ScannedDocument) -> Void, failed: @escaping (String) -> Void) {
        guard !pages.isEmpty else { return failed("That file could not be opened.") }
        Task {
            let rows = await Task.detached(priority: .userInitiated) { pages.flatMap(textRows) }.value
            let doc = ScanParser.parse(rows)
            if doc.isEmpty { failed("No prices could be read. Try again with the paper flat and well lit.") } else { then(doc) }
        }
    }

    /// The text of a page as rows: pieces at the same height belong together (an item and its price).
    nonisolated static func textRows(_ image: CGImage) -> [[String]] {
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = false   // it "corrects" codes and prices
        let supported = (try? request.supportedRecognitionLanguages()) ?? []
        let wanted = ["en-US", "ar-SA", "fr-FR"].filter(supported.contains)
        if !wanted.isEmpty { request.recognitionLanguages = wanted }
        request.automaticallyDetectsLanguage = true
        try? VNImageRequestHandler(cgImage: image).perform([request])
        let pieces = (request.results ?? []).compactMap { r in r.topCandidates(1).first.map { (text: $0.string, box: r.boundingBox) } }
            .sorted { $0.box.midY > $1.box.midY }
        var rows: [[(text: String, box: CGRect)]] = []
        for p in pieces {
            if let last = rows.last?.last, abs(last.box.midY - p.box.midY) < min(last.box.height, p.box.height) * 0.6 {
                rows[rows.count - 1].append(p)
            } else {
                rows.append([p])
            }
        }
        return rows.map { $0.sorted { $0.box.minX < $1.box.minX }.map(\.text) }
    }

    #if os(iOS) && !targetEnvironment(macCatalyst)
    private final class CameraDelegate: NSObject, VNDocumentCameraViewControllerDelegate {
        static var current: CameraDelegate?
        let then: ([CGImage]) -> Void, failed: (String) -> Void
        init(then: @escaping ([CGImage]) -> Void, failed: @escaping (String) -> Void) { self.then = then; self.failed = failed }

        private func close(_ c: VNDocumentCameraViewController, _ done: @escaping () -> Void) {
            c.dismiss(animated: true, completion: done)
            CameraDelegate.current = nil
        }
        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFinishWith scan: VNDocumentCameraScan) {
            let pages = (0..<scan.pageCount).compactMap { upright(scan.imageOfPage(at: $0)) }
            let then = then
            close(controller) { then(pages) }
        }
        func documentCameraViewControllerDidCancel(_ controller: VNDocumentCameraViewController) { close(controller) {} }
        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFailWithError error: Error) {
            let failed = failed
            close(controller) { failed(error.localizedDescription) }
        }
        private func upright(_ i: UIImage) -> CGImage? {
            if i.imageOrientation == .up { return i.cgImage }
            return UIGraphicsImageRenderer(size: i.size).image { _ in i.draw(at: .zero) }.cgImage
        }
    }
    #endif
}

/// "Scan with the camera" and "Choose a picture or PDF", for use inside a menu.
struct ScanMenuItems: View {
    @Environment(Store.self) private var store
    let then: (ScannedDocument) -> Void

    var body: some View {
        if DocumentScanner.hasCamera {
            Button { DocumentScanner.scan(then: then, failed: fail) } label: { Label("Scan with the camera", systemImage: "doc.viewfinder") }
        }
        Button { DocumentScanner.pickFile(then: then, failed: fail) } label: { Label("Read a picture or PDF", systemImage: "doc.text.image") }
    }

    private func fail(_ message: String) { store.lastError = message }
}

extension Store {
    /// A new order (from a quotation) or expense (from a receipt or invoice), filled in for checking.
    func draft(from scan: ScannedDocument, entityId: UUID) -> PurchaseOrder {
        var o = PurchaseOrder(type: scan.isQuote ? .order : .expense, title: "", entityId: entityId, status: "", requestedBy: data.currentUserId)
        o.supplier = scan.supplier
        o.supplierEmail = scan.email
        o.items = scan.items.map { OrderLine(name: $0.name, qty: $0.qty, unitPrice: $0.unitPrice) }
        if o.items.isEmpty, let t = scan.total { o.items = [OrderLine(name: scan.isQuote ? "Quotation" : "Receipt", unitPrice: t)] }
        o.title = scan.items.count == 1 ? scan.items[0].name : [scan.supplier, scan.isQuote ? "quotation" : "purchase"].filter { !$0.isEmpty }.joined(separator: " ")
        if !scan.isQuote { o.lpo = scan.number }
        var notes = [scan.number.isEmpty ? nil : "\(scan.isQuote ? "Quotation" : "Document") \(scan.number)", scan.date.map { "dated \($0.formatted(date: .abbreviated, time: .omitted))" }].compactMap { $0 }.joined(separator: ", ")
        // The paper's own total, when the lines don't add up to it (VAT, delivery, or a line that was misread).
        if let t = scan.total, abs(t - o.amount) > 0.05 { notes += (notes.isEmpty ? "" : ". ") + "Total on the document: \(money(t))" }
        o.notes = notes
        return o
    }
}

// MARK: - Quote comparison

/// Enter or scan each supplier's prices, see them ranked, and put the chosen quote on the order.
struct QuoteCompareView: View {
    let title: String
    let items: [OrderLine]
    @Binding var quotes: [SupplierQuote]
    let onUse: (RankedQuote, _ summary: String, _ saving: Double) -> Void
    @Environment(Store.self) private var store
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let ranked = QuoteComparison.rank(quotes, items: items)
        let savings = QuoteComparison.savings(ranked)
        VStack(spacing: 0) {
            HStack {
                Text("Compare supplier quotes").font(.headline)
                Spacer()
                Button("Close") { dismiss() }.keyboardShortcut(.cancelAction)
            }
            .padding()
            Form {
                if !ranked.isEmpty {
                    Section {
                        ForEach(ranked) { r in result(r, ranked, savings.vsNext) }
                    } header: { Text("Ranking") } footer: {
                        if ranked.filter(\.complete).count > 1 {
                            Text("L1 saves \(store.money(savings.vsNext)) against L2 and \(store.money(savings.vsHighest)) against the highest quote.")
                        }
                    }
                }
                ForEach($quotes) { $q in supplier($q) }
                Section {
                    Button { quotes.append(SupplierQuote()) } label: { Label("Add a supplier", systemImage: "plus") }
                    Button { export(ranked, savings) } label: { Label("Export the comparison (CSV)", systemImage: "square.and.arrow.up") }.disabled(ranked.isEmpty)
                }
            }
            .formStyle(.grouped)
        }
        .mkSheet(620, 700)
    }

    private func result(_ r: RankedQuote, _ ranked: [RankedQuote], _ saving: Double) -> some View {
        let best = r.rank == 1 && r.complete
        return HStack(spacing: 12) {
            Text("L\(r.rank)").font(.headline).foregroundStyle(best ? Color.green : .secondary).frame(width: 34)
            VStack(alignment: .leading, spacing: 2) {
                Text(r.quote.supplier).bold().lineLimit(1)
                Text(r.complete ? (r.quote.deliveryDays.isEmpty ? "All prices in" : "Delivery in \(r.quote.deliveryDays) days") : "Prices missing")
                    .font(.caption).foregroundStyle(r.complete ? Color.secondary : Color.orange)
            }
            Spacer()
            Text(store.money(r.total)).monospacedDigit().fontWeight(best ? .bold : .regular)
            Button("Use") {
                onUse(r, QuoteComparison.summary(ranked, money: store.money), r.rank == 1 ? saving : 0)
                dismiss()
            }
            .buttonStyle(.bordered).tint(best ? .green : .accentColor).disabled(!r.complete)
            .accessibilityLabel("Use the quote from \(r.quote.supplier)")
        }
    }

    private func supplier(_ q: Binding<SupplierQuote>) -> some View {
        let number = (quotes.firstIndex { $0.id == q.wrappedValue.id } ?? 0) + 1
        return Section {
            TextField("Supplier", text: q.supplier)
            ForEach(items) { it in
                LabeledContent {
                    TextField("Unit price", value: Binding(get: { q.wrappedValue.prices[it.id] }, set: { q.wrappedValue.prices[it.id] = $0 }), format: .number)
                        .multilineTextAlignment(.trailing).mkWidth(130)
                        #if os(iOS)
                        .keyboardType(.decimalPad)
                        #endif
                } label: {
                    Text(it.name).lineLimit(2)
                    Text("\(it.qty.formatted()) needed").font(.caption)
                }
            }
            LabeledContent("Delivery (days)") { TextField("Days", text: q.deliveryDays).multilineTextAlignment(.trailing) }
            TextField("Email", text: q.email)
            TextField("Notes", text: q.notes)
            LabeledContent("Total") { Text(store.money(q.wrappedValue.total(items))).monospacedDigit().bold() }
        } header: {
            HStack {
                Text(q.wrappedValue.supplier.isEmpty ? "Supplier \(number)" : q.wrappedValue.supplier)
                Spacer()
                Menu { ScanMenuItems { fill(q, $0) } } label: { Label("Scan quote", systemImage: "doc.viewfinder").font(.caption) }.fixedSize()
                if quotes.count > 2 {
                    Button { let id = q.wrappedValue.id; DispatchQueue.main.async { quotes.removeAll { $0.id == id } } } label: { Image(systemName: "trash") }
                        .buttonStyle(.borderless).accessibilityLabel("Remove this supplier")
                }
            }
        }
    }

    private func fill(_ q: Binding<SupplierQuote>, _ scan: ScannedDocument) {
        if q.wrappedValue.supplier.isEmpty { q.wrappedValue.supplier = scan.supplier }
        if q.wrappedValue.email.isEmpty { q.wrappedValue.email = scan.email }
        if q.wrappedValue.deliveryDays.isEmpty { q.wrappedValue.deliveryDays = scan.deliveryDays }
        let found = QuoteComparison.prices(from: scan, for: items)
        q.wrappedValue.prices.merge(found) { $1 }
        if found.count < items.count {
            store.lastError = found.isEmpty ? "No prices matched the order's items. Enter them by hand." : "\(found.count) of \(items.count) prices were read. Enter the others by hand."
        }
    }

    private func export(_ ranked: [RankedQuote], _ savings: (vsNext: Double, vsHighest: Double)) {
        func row(_ cells: [String]) -> String { cells.map(csvEscape).joined(separator: ",") }
        var lines = [row(["Item", "Qty"] + ranked.map { "L\($0.rank) \($0.quote.supplier) (unit)" })]
        lines += items.map { it in row([it.name, String(it.qty)] + ranked.map { $0.quote.prices[it.id].map { String($0) } ?? "" }) }
        lines += [row(["Total", ""] + ranked.map { String($0.total) }), row(["Delivery (days)", ""] + ranked.map(\.quote.deliveryDays)), row(["Notes", ""] + ranked.map(\.quote.notes)), "",
                  row(["Saving vs L2", String(savings.vsNext)]), row(["Saving vs highest", String(savings.vsHighest)])]
        let name = title.components(separatedBy: CharacterSet.alphanumerics.inverted).filter { !$0.isEmpty }.joined(separator: "-")
        saveText(lines.joined(separator: "\n"), name: "quotes-\(name.isEmpty ? "order" : String(name.prefix(40))).csv")
    }
}
