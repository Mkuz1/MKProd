import Foundation

/// Debug builds only: `-MKPreview <screen>` opens the app on sample data at a given screen, so the
/// CI simulator run can take screenshots without signing in. Release builds never enter it.
enum PreviewMode {
    #if DEBUG
    static let screen: String? = {
        let a = ProcessInfo.processInfo.arguments
        guard let i = a.firstIndex(of: "-MKPreview"), i + 1 < a.count else { return nil }
        return a[i + 1]
    }()
    /// `-MKQuiet`: skip the notification permission prompt (CI screenshots of the sign-in screen).
    static let quiet = ProcessInfo.processInfo.arguments.contains("-MKQuiet")
    #else
    static let screen: String? = nil
    static let quiet = false
    #endif

    static var on: Bool { screen != nil }

    static func apply(_ store: Store) {
        guard let screen else { return }
        store.resetToSample()
        #if DEBUG
        addSampleFinance(&store.data)
        #endif
        switch screen {
        case "inbox": store.selection = .inbox
        case "mytasks": store.selection = .myTasks
        case "list": store.selection = store.data.lists.first.map { .list($0.id) } ?? .everything
        case "task":
            store.selection = store.data.lists.first.map { .list($0.id) } ?? .everything
            store.openTaskId = store.data.tasks.first { $0.parentId == nil }?.id
        case "orders": store.selection = .finOrders
        case "newfromscan", "quotes", "lock":
            store.selection = .finOrders   // OrdersView opens the sheet itself
            #if os(iOS) && DEBUG
            if screen == "lock" { Task { @MainActor in AppLock.shared.preview() } }
            #endif
        case "budgets": store.selection = .finBudgets
        case "dashboard": store.selection = .finDashboard
        case "docs": store.selection = .docs
        case "settings": store.selection = .home; store.showSettings = true
        case "approvals": store.selection = .finApprovals
        case "contracts": store.selection = .finContracts
        case "savings": store.selection = .finSavings
        case "catalog": store.selection = .finCatalog
        case "analytics": store.selection = .finAnalytics
        case "alerts": store.selection = .finAlerts
        case "more": store.selection = nil
        default: store.selection = .home
        }
    }

    #if DEBUG
    /// An invented quotation, read by the same parser as a scanned one.
    static let sampleQuote = ScanParser.parse([["Oasis Irrigation Trading LLC"], ["QUOTATION"], ["Quotation No: Q-2041", "Date: 14/12/2026"], ["sales@oasis.example"], ["Item", "Qty", "Unit price", "Total"],
                                               ["1", "Drip hose, 100 m", "24", "185.00", "4,440.00"], ["2", "Pressure regulator", "6", "240.00", "1,440.00"], ["3", "Filter, 2 inch", "6", "165.00", "990.00"],
                                               ["Subtotal", "6,870.00"], ["VAT 5%", "343.50"], ["Grand total", "AED 7,213.50"], ["Delivery: 10 days"]])

    static func sampleQuotes(_ items: [OrderLine]) -> [SupplierQuote] {
        zip(["Oasis Irrigation Trading LLC", "Blue Loop Systems", "Terra Supplies"], [(1.0, "10"), (1.08, "5"), (0.96, "14")]).enumerated().map { i, x in
            var q = SupplierQuote(supplier: x.0, deliveryDays: x.1.1)
            for (n, it) in items.enumerated() where !(i == 2 && n == 2) { q.prices[it.id] = (it.unitPrice * x.1.0).rounded() }
            return q
        }
    }

    /// Made-up budgets, orders, savings and contracts, so the finance screens are not empty in screenshots.
    private static func addSampleFinance(_ d: inout AppData) {
        d.members[0].name = "Maya Karam"
        let me = d.currentUserId, today = Date().startOfDay, year = Calendar.current.component(.year, from: today)
        let farm = FinEntity(name: "Green Valley Farms", code: "GVF"), shop = FinEntity(name: "Farm Shop", code: "SHOP")
        d.entities = [farm, shop]
        func budget(_ e: FinEntity, _ category: String, _ lines: [(String, Double)]) -> Budget {
            Budget(entityId: e.id, year: year, category: category, lineItems: lines.map { BudgetLine(name: $0.0, allocated: $0.1) })
        }
        let equipment = budget(farm, "Equipment", [("Irrigation", 180_000), ("Tools", 45_000)])
        let supplies = budget(farm, "Supplies", [("Seeds and soil", 90_000), ("Packaging", 38_000)])
        let store = budget(shop, "Store", [("Shelving", 32_000), ("Signs", 12_000)])
        d.budgets = [equipment, supplies, store]
        func order(_ title: String, _ b: Budget, _ line: Int, _ supplier: String, _ qty: Double, _ price: Double, _ status: String, _ daysAgo: Int, _ category: String) {
            d.orders.append(PurchaseOrder(number: 1001 + d.orders.count, title: title, entityId: b.entityId, budgetId: b.id, lineItemId: b.lineItems[line].id,
                                          supplier: supplier, items: [OrderLine(name: title, qty: qty, unitPrice: price)], itemCategory: category,
                                          status: status, requestedBy: me, requestedDate: today.adding(days: -daysAgo)))
        }
        order("Drip irrigation kits", equipment, 0, "Oasis Irrigation", 24, 2_450, OrderStatus.completed, 96, "Equipment")
        order("Water recycling unit", equipment, 0, "Blue Loop Systems", 1, 64_000, "Pending Manager", 3, "Equipment")
        order("Pruning tools", equipment, 1, "Harvest Tools Co.", 40, 310, OrderStatus.delivered, 40, "Tools")
        order("Organic soil mix", supplies, 0, "Terra Supplies", 120, 285, OrderStatus.ordered, 18, "Supplies")
        order("Vegetable seeds", supplies, 0, "Terra Supplies", 300, 62, OrderStatus.completed, 71, "Supplies")
        order("Paper produce boxes", supplies, 1, "PackRight", 5_000, 3.4, OrderStatus.approved, 9, "Packaging")
        order("Oak display shelves", store, 0, "Woodline", 8, 2_150, OrderStatus.completed, 55, "Furniture")
        order("Window signs", store, 1, "Bright Signs", 4, 1_150, "Pending Manager", 2, "Marketing")
        d.savings = [Saving(entityId: farm.id, budgetId: equipment.id, lineItemId: equipment.lineItems[0].id, type: "Negotiation", amount: 6_200, date: today.adding(days: -90), recordedBy: me),
                     Saving(entityId: farm.id, budgetId: supplies.id, lineItemId: supplies.lineItems[1].id, type: "Bulk discount", amount: 2_900, date: today.adding(days: -9), recordedBy: me)]
        d.catalog = [("Drip hose, 100 m", "Equipment", 185, "roll", "Oasis Irrigation"), ("Organic soil mix", "Supplies", 285, "bag", "Terra Supplies"),
                     ("Pruning shears", "Tools", 95, "pcs", "Harvest Tools Co."), ("Paper produce box", "Packaging", 3.4, "pcs", "PackRight")]
            .map { CatalogItem(name: $0.0, category: $0.1, unitPrice: $0.2, unit: $0.3, supplier: $0.4, addedBy: me) }
        d.contracts = [Contract(entityId: farm.id, title: "Irrigation maintenance", supplier: "Oasis Irrigation", type: "Service", value: 36_000, startDate: today.adding(days: -200), endDate: today.adding(days: 165)),
                       Contract(entityId: shop.id, title: "Card payments", supplier: "PayPoint", type: "Service", value: 9_600, startDate: today.adding(days: -330), endDate: today.adding(days: 35))]
    }
    #endif
}
