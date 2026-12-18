import SwiftUI
import UniformTypeIdentifiers
#if os(macOS)
import AppKit
#else
import UIKit
#endif

/// The few things that differ between the Mac app and the iPhone/iPad app: clipboard, opening
/// links and files, file pickers, alerts. Everything else in MK Prod is the same SwiftUI code.
enum Platform {
    #if os(macOS)
    static let isMac = true
    #else
    static let isMac = false
    #endif

    /// True on an iPhone, or an iPad window narrow enough to collapse to one column.
    static var isPhone: Bool {
        #if os(iOS)
        UIDevice.current.userInterfaceIdiom == .phone
        #else
        false
        #endif
    }

    static func copy(_ text: String) {
        #if os(macOS)
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(text, forType: .string)
        #else
        UIPasteboard.general.string = text
        #endif
    }

    static func open(_ url: URL) {
        #if os(macOS)
        NSWorkspace.shared.open(url)
        #else
        if url.isFileURL { share([url]) } else { UIApplication.shared.open(url) }
        #endif
    }

    /// Shows a file where it lives: Finder on the Mac, the share sheet on iPhone and iPad.
    static func reveal(_ url: URL) {
        #if os(macOS)
        NSWorkspace.shared.activateFileViewerSelecting([url])
        #else
        share([url])
        #endif
    }

    /// Whether ⌘ is held during a click (multi-select). Always false on touch screens.
    static var commandKeyDown: Bool {
        #if os(macOS)
        NSEvent.modifierFlags.contains(.command)
        #else
        false
        #endif
    }

    // MARK: Alerts

    /// Asks a yes/no question; `then` runs only when the person confirms.
    static func confirm(_ title: String, _ message: String, ok: String, then: @escaping () -> Void) {
        #if os(macOS)
        let a = NSAlert()
        a.messageText = title
        a.informativeText = message
        a.addButton(withTitle: ok)
        a.addButton(withTitle: "Cancel")
        if a.runModal() == .alertFirstButtonReturn { then() }
        #else
        let a = UIAlertController(title: title, message: message, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Cancel", style: .cancel))
        // Run after the alert has gone, so `then` can present another alert (e.g. ask for a password).
        a.addAction(UIAlertAction(title: ok, style: .destructive) { _ in DispatchQueue.main.asyncAfter(deadline: .now() + 0.35, execute: then) })
        present(a)
        #endif
    }

    /// Shows a one-time secret (invite code, temporary password, recovery code) with a Copy button.
    static func showSecret(_ title: String, _ message: String, _ secret: String) {
        #if os(macOS)
        let a = NSAlert()
        a.messageText = title
        a.informativeText = message + "\n\n" + secret
        a.addButton(withTitle: "Copy & Close")
        a.addButton(withTitle: "Close")
        if a.runModal() == .alertFirstButtonReturn { copy(secret) }
        #else
        let a = UIAlertController(title: title, message: message + "\n\n" + secret, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Copy & Close", style: .default) { _ in copy(secret) })
        a.addAction(UIAlertAction(title: "Close", style: .cancel))
        present(a)
        #endif
    }

    /// Asks for the account password in a secure field.
    static func askPassword(_ message: String, then: @escaping (String) -> Void) {
        #if os(macOS)
        let a = NSAlert()
        a.messageText = "Enter your password"
        a.informativeText = message
        let field = NSSecureTextField(frame: NSRect(x: 0, y: 0, width: 260, height: 24))
        a.accessoryView = field
        a.addButton(withTitle: "Continue")
        a.addButton(withTitle: "Cancel")
        a.window.initialFirstResponder = field
        if a.runModal() == .alertFirstButtonReturn, !field.stringValue.isEmpty { then(field.stringValue) }
        #else
        let a = UIAlertController(title: "Enter your password", message: message, preferredStyle: .alert)
        a.addTextField { $0.isSecureTextEntry = true; $0.textContentType = .password; $0.placeholder = "Password" }
        a.addAction(UIAlertAction(title: "Cancel", style: .cancel))
        a.addAction(UIAlertAction(title: "Continue", style: .default) { [weak a] _ in
            if let pw = a?.textFields?.first?.text, !pw.isEmpty { then(pw) }
        })
        present(a)
        #endif
    }

    // MARK: Files

    /// Saves a file the person names (Mac) or exports it to Files, AirDrop, Mail… (iPhone, iPad).
    /// `write` fills the file at the URL it is given.
    static func save(name: String, types: [UTType], message: String? = nil, write: @escaping (URL) throws -> Void, failed: @escaping (Error) -> Void = { _ in }) {
        #if os(macOS)
        let p = NSSavePanel()
        p.allowedContentTypes = types
        p.nameFieldStringValue = name
        if let message { p.message = message }
        guard p.runModal() == .OK, let url = p.url else { return }
        do { try write(url) } catch { failed(error) }
        #else
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        do {
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            let url = dir.appendingPathComponent(name)
            try write(url)
            share([url])
        } catch { failed(error) }
        #endif
    }

    /// Lets the person pick files to read; `then` gets local copies (iPhone, iPad) or the files themselves (Mac).
    static func pick(types: [UTType], message: String? = nil, multiple: Bool = false, then: @escaping ([URL]) -> Void) {
        #if os(macOS)
        let p = NSOpenPanel()
        p.allowedContentTypes = types
        p.allowsMultipleSelection = multiple
        if let message { p.message = message }
        if p.runModal() == .OK, !p.urls.isEmpty { then(p.urls) }
        #else
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: true)
        picker.allowsMultipleSelection = multiple
        let d = PickerDelegate(then: then)
        PickerDelegate.current = d
        picker.delegate = d
        present(picker)
        #endif
    }

    #if os(iOS)
    /// The share sheet: Save to Files, AirDrop, Mail, Messages, Teams…
    static func share(_ items: [Any]) {
        let vc = UIActivityViewController(activityItems: items, applicationActivities: nil)
        if let pop = vc.popoverPresentationController, let view = topController?.view {
            pop.sourceView = view
            pop.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY, width: 0, height: 0)
            pop.permittedArrowDirections = []
        }
        present(vc)
    }

    static var topController: UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let scene = scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
        var vc = scene?.windows.first(where: \.isKeyWindow)?.rootViewController ?? scene?.windows.first?.rootViewController
        while let p = vc?.presentedViewController { vc = p }
        return vc
    }

    static func present(_ vc: UIViewController) {
        topController?.present(vc, animated: true)
    }

    private final class PickerDelegate: NSObject, UIDocumentPickerDelegate {
        static var current: PickerDelegate?
        let then: ([URL]) -> Void
        init(then: @escaping ([URL]) -> Void) { self.then = then }
        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
            then(urls); PickerDelegate.current = nil
        }
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { PickerDelegate.current = nil }
    }
    #endif

    /// The notification posted when the app comes back to the front.
    static var didBecomeActive: Notification.Name {
        #if os(macOS)
        NSApplication.didBecomeActiveNotification
        #else
        UIApplication.didBecomeActiveNotification
        #endif
    }
}

/// Opens the app's settings: the Settings window on the Mac, a sheet on iPhone and iPad.
struct SettingsButton<Label: View>: View {
    @Environment(Store.self) private var store
    @ViewBuilder var label: () -> Label

    var body: some View {
        #if os(macOS)
        SettingsLink(label: label)
        #else
        Button(action: { store.showSettings = true }, label: label)
        #endif
    }
}

#if os(iOS)
// Mac-only SwiftUI styles and colours, mapped to their closest iOS equivalents so the shared
// views compile unchanged.
typealias NSColor = UIColor

extension UIColor {
    static var windowBackgroundColor: UIColor { .systemBackground }
    static var textBackgroundColor: UIColor { .secondarySystemBackground }
    static var controlBackgroundColor: UIColor { .secondarySystemBackground }
}

extension Color {
    init(nsColor: UIColor) { self.init(uiColor: nsColor) }
}

extension PrimitiveButtonStyle where Self == BorderlessButtonStyle {
    static var link: BorderlessButtonStyle { .borderless }
}

struct CheckboxToggleStyle: ToggleStyle {
    func makeBody(configuration: Configuration) -> some View {
        Button { configuration.isOn.toggle() } label: {
            HStack(spacing: 6) {
                Image(systemName: configuration.isOn ? "checkmark.square.fill" : "square")
                    .foregroundStyle(configuration.isOn ? Color.accentColor : .secondary)
                configuration.label
            }
        }
        .buttonStyle(.plain)
    }
}

extension ToggleStyle where Self == CheckboxToggleStyle {
    static var checkbox: CheckboxToggleStyle { .init() }
}

extension View {
    /// Escape key handling exists only on the Mac.
    func onExitCommand(perform action: (() -> Void)?) -> some View { self }
}
#endif

extension View {
    /// A fixed width on the Mac; on iPhone and iPad at most that wide, so narrow screens don't
    /// push the layout off the edges.
    @ViewBuilder func mkWidth(_ width: CGFloat, alignment: Alignment = .center) -> some View {
        #if os(macOS)
        frame(width: width, alignment: alignment)
        #else
        frame(maxWidth: width, alignment: alignment)
        #endif
    }

    /// A sheet's fixed size on the Mac; iPhone and iPad size sheets themselves.
    @ViewBuilder func mkSheet(_ width: CGFloat, _ height: CGFloat) -> some View {
        #if os(macOS)
        frame(width: width, height: height)
        #else
        self
        #endif
    }
}

/// An HStack that scrolls sideways on iPhone, where a Mac toolbar row doesn't fit.
struct PhoneHScroll<Content: View>: View {
    @ViewBuilder var content: () -> Content

    var body: some View {
        if Platform.isPhone {
            ScrollView(.horizontal, showsIndicators: false) { HStack(content: content) }
        } else {
            HStack(content: content)
        }
    }
}
