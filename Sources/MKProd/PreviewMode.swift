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
        switch screen {
        case "inbox": store.selection = .inbox
        case "mytasks": store.selection = .myTasks
        case "list": store.selection = store.data.lists.first.map { .list($0.id) } ?? .everything
        case "task":
            store.selection = store.data.lists.first.map { .list($0.id) } ?? .everything
            store.openTaskId = store.data.tasks.first { $0.parentId == nil }?.id
        case "orders": store.selection = .finOrders
        case "budgets": store.selection = .finBudgets
        case "dashboard": store.selection = .finDashboard
        case "docs": store.selection = .docs
        case "settings": store.selection = .home; store.showSettings = true
        case "approvals": store.selection = .finApprovals
        case "more": store.selection = nil
        default: store.selection = .home
        }
    }
}
