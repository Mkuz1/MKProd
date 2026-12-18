import SwiftUI

/// iPhone tabs. On iOS 26 the system draws the tab bar in Liquid Glass.
enum PhoneTab: Hashable { case home, tasks, inbox, approvals, more }

extension PhoneTab {
    /// The tab a sidebar destination lives in (everything else opens under More).
    static func `for`(_ item: SidebarItem?) -> PhoneTab {
        switch item {
        case .home: .home
        case nil: .more
        case .myTasks: .tasks
        case .inbox: .inbox
        case .finApprovals: .approvals
        default: .more
        }
    }
}

/// iPhone layout: a tab bar for the places people use every day, and More for the full sidebar.
/// Taps elsewhere in the app still set `store.selection`; this view moves to the matching tab.
struct PhoneTabsView: View {
    @Environment(Store.self) private var store

    var body: some View {
        @Bindable var store = store
        TabView(selection: $store.phoneTab) {
            page(.home) { HomeView() }
                .tabItem { Label("Home", systemImage: "house.fill") }
                .tag(PhoneTab.home)
            page(.tasks) { TaskContainerView(location: .myTasks) }
                .tabItem { Label("My Tasks", systemImage: "checklist") }
                .tag(PhoneTab.tasks)
            page(.inbox) { InboxView() }
                .tabItem { Label("Inbox", systemImage: "tray.fill") }
                .badge(store.unreadCount)
                .tag(PhoneTab.inbox)
            page(.approvals) { OrdersView(approvalsOnly: true) }
                .tabItem { Label("Approvals", systemImage: "checkmark.seal.fill") }
                .badge(approvals)
                .tag(PhoneTab.approvals)
            more
                .tabItem { Label("More", systemImage: "square.grid.2x2.fill") }
                .tag(PhoneTab.more)
        }
        .mkMinimizeTabBarOnScroll()
        .sensoryFeedback(.selection, trigger: store.phoneTab)
        .onAppear { store.phoneTab = .for(store.selection) }
        .onChange(of: store.selection) { _, item in
            let tab = PhoneTab.for(item)
            if tab != store.phoneTab { withAnimation(.snappy) { store.phoneTab = tab } }
        }
        .onChange(of: store.phoneTab) { _, tab in
            // Keep the sidebar selection in step so Home/Inbox/… highlight correctly under More.
            let target: SidebarItem? = switch tab {
            case .home: .home
            case .tasks: .myTasks
            case .inbox: .inbox
            case .approvals: .finApprovals
            case .more: nil
            }
            if let target, store.selection != target { store.selection = target }
        }
    }

    private var approvals: Int {
        store.data.orders.filter { store.canApprove($0, member: store.data.currentUserId) }.count
    }

    private func page<C: View>(_ tab: PhoneTab, @ViewBuilder _ content: () -> C) -> some View {
        NavigationStack {
            content()
                .background(MKBackdrop())
                .toolbar { PhoneToolbar() }
        }
    }

    /// The full sidebar; picking a page pushes it. Only destinations that belong to More are
    /// shown selected here, so opening the tab shows the list, not the last page.
    private var more: some View {
        let selection = Binding<SidebarItem?>(
            get: { PhoneTab.for(store.selection) == .more ? store.selection : nil },
            set: { store.selection = $0 })
        return NavigationSplitView {
            SidebarView(selection: selection)
                .navigationTitle(store.data.workspaceName.isEmpty ? "More" : store.data.workspaceName)
                .toolbar { PhoneToolbar() }
        } detail: {
            if let item = selection.wrappedValue {
                DetailRouter(item: item)
                    .id(item)
                    .background(MKBackdrop())
            }
        }
    }
}

/// Search, timer and settings, top right on every iPhone tab.
struct PhoneToolbar: ToolbarContent {
    @Environment(Store.self) private var store

    var body: some ToolbarContent {
        ToolbarItemGroup(placement: .primaryAction) {
            TimerToolbarButton()
            Button { store.showCommandPalette = true } label: { Image(systemName: "magnifyingglass") }
                .accessibilityLabel("Search")
            Button { store.showSettings = true } label: { Image(systemName: "gearshape") }
                .accessibilityLabel("Settings")
        }
    }
}

extension View {
    /// iOS 26: the glass tab bar shrinks while scrolling down, like Apple's own apps.
    @ViewBuilder func mkMinimizeTabBarOnScroll() -> some View {
        #if os(iOS) && compiler(>=6.2)
        if #available(iOS 26.0, *) { self.tabBarMinimizeBehavior(.onScrollDown) } else { self }
        #else
        self
        #endif
    }
}
