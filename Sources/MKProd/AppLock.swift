#if os(iOS)
import LocalAuthentication
import SwiftUI
import UIKit

/// Locks the app behind Face ID, Touch ID or the device passcode. A setting of this device, off until turned on.
/// The lock is a window above everything, so open sheets and alerts are covered too, also in the app switcher.
@MainActor
@Observable
final class AppLock {
    static let shared = AppLock()
    static let delays = [0, 1, 5, 15]

    private(set) var enabled = UserDefaults.standard.bool(forKey: "appLock")
    /// Minutes away from the app before it asks again.
    var delay = UserDefaults.standard.integer(forKey: "appLockDelay") {
        didSet { UserDefaults.standard.set(delay, forKey: "appLockDelay") }
    }
    private(set) var locked = false
    private(set) var problem: String?
    @ObservationIgnored private var asking = false
    @ObservationIgnored private var leftAt: Date?
    @ObservationIgnored private var window: UIWindow?
    @ObservationIgnored private var started = false

    /// "Face ID", "Touch ID", … or "passcode" when none is set up; nil when the device has no passcode at all.
    static var method: String? {
        let c = LAContext()
        guard c.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { return nil }
        guard c.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: nil) else { return "passcode" }
        switch c.biometryType {
        case .faceID: return "Face ID"
        case .touchID: return "Touch ID"
        case .opticID: return "Optic ID"
        default: return "passcode"
        }
    }

    /// Called once the first screen is up.
    func start() {
        guard !started else { return }
        started = true
        let nc = NotificationCenter.default
        nc.addObserver(forName: UIApplication.willResignActiveNotification, object: nil, queue: .main) { _ in MainActor.assumeIsolated { AppLock.shared.leaving() } }
        nc.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { _ in MainActor.assumeIsolated { AppLock.shared.left() } }
        nc.addObserver(forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main) { _ in MainActor.assumeIsolated { AppLock.shared.returned() } }
        if enabled { lock() }
    }

    /// Turning the lock on or off needs the owner too.
    func set(_ on: Bool) {
        guard on != enabled else { return }
        ask(on ? "Turn on the lock for MK Prod" : "Turn off the lock for MK Prod") { ok in
            guard ok else { return }
            self.enabled = on
            UserDefaults.standard.set(on, forKey: "appLock")
        }
    }

    func unlock() {
        guard locked else { return }
        ask("Unlock MK Prod") { ok in if ok { self.locked = false; self.cover(false) } }
    }

    #if DEBUG
    func preview() { locked = true; cover(true) }
    #endif

    private func lock() {
        locked = true
        cover(true)
        if UIApplication.shared.applicationState == .active { unlock() }
    }

    /// Hides the content in the app switcher. The Face ID prompt itself also makes the app inactive: not then.
    private func leaving() { if enabled, !asking { cover(true) } }

    private func left() { if enabled, !locked { leftAt = Date() } }

    private func returned() {
        guard enabled, !asking else { return }
        if let t = leftAt, Date().timeIntervalSince(t) >= Double(delay * 60) { locked = true }
        leftAt = nil
        if locked { cover(true); unlock() } else { cover(false) }
    }

    private func ask(_ reason: String, _ done: @escaping (Bool) -> Void) {
        guard !asking else { return }
        problem = nil
        let c = LAContext()
        var error: NSError?
        guard c.canEvaluatePolicy(.deviceOwnerAuthentication, error: &error) else {
            // The passcode was removed from the device (which itself needs the passcode): there is nothing left to ask for.
            if (error as? LAError)?.code == .passcodeNotSet, enabled {
                enabled = false
                UserDefaults.standard.set(false, forKey: "appLock")
                done(true)
            } else {
                problem = error?.localizedDescription
                done(false)
            }
            return
        }
        asking = true
        c.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: reason) { ok, _ in
            DispatchQueue.main.async {
                self.asking = false
                done(ok)
            }
        }
    }

    private func cover(_ on: Bool) {
        guard on else { window?.isHidden = true; window = nil; return }
        guard window == nil else { return }
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard let scene = scenes.first(where: { $0.activationState != .unattached }) ?? scenes.first else { return }
        scene.windows.forEach { $0.endEditing(true) }
        let w = UIWindow(windowScene: scene)
        w.windowLevel = .alert + 1
        w.rootViewController = UIHostingController(rootView: LockScreen())
        w.isHidden = false
        window = w
    }
}

private struct LockScreen: View {
    private var lock = AppLock.shared

    var body: some View {
        VStack(spacing: 18) {
            Image("Logo").resizable().scaledToFit().frame(width: 84, height: 84).accessibilityHidden(true)
            if lock.locked {
                Text("MK Prod is locked").font(.title2.bold())
                if let p = lock.problem { Text(p).font(.callout).foregroundStyle(.secondary).multilineTextAlignment(.center) }
                Button { lock.unlock() } label: { Label("Unlock", systemImage: icon).padding(.horizontal, 14) }
                    .buttonStyle(.borderedProminent).controlSize(.large)
            }
        }
        .padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(MKBackdrop().ignoresSafeArea())
        .background(Color(uiColor: .systemBackground).ignoresSafeArea())
        .tint(Color.mkAccent)
    }

    private var icon: String {
        switch AppLock.method {
        case "Face ID": "faceid"
        case "Touch ID": "touchid"
        default: "lock.open"
        }
    }
}

/// The lock's settings, for the General page.
struct AppLockSettings: View {
    private var lock = AppLock.shared

    var body: some View {
        @Bindable var lock = lock
        let method = AppLock.method
        Section {
            Toggle(isOn: Binding(get: { lock.enabled }, set: { lock.set($0) })) {
                Text(method == nil || method == "passcode" ? "Lock with the device passcode" : "Lock with \(method!)")
            }
            .disabled(method == nil)
            if lock.enabled {
                Picker("Ask again", selection: $lock.delay) {
                    ForEach(AppLock.delays, id: \.self) { m in Text(m == 0 ? "Every time" : m == 1 ? "After 1 minute" : "After \(m) minutes").tag(m) }
                }
            }
        } header: { Text("App lock") } footer: {
            Text(method == nil ? "Set a passcode on this device first." : "For this device only. The content is also hidden in the app switcher.")
        }
    }
}
#endif
