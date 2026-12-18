import SwiftUI

/// First screen until the person is signed in and has a workspace open: sign in or create an
/// account, then the extra steps the server may ask for (two-factor code, email confirmation),
/// then pick or create a workspace. Formal Liquid Glass look: grouped background, white field
/// groups, a full-width accent glass button, haptics on success and error.
struct WelcomeView: View {
    @Environment(Store.self) private var store

    enum Mode: String, CaseIterable, Identifiable { case signIn = "Sign in", create = "Create account"; var id: String { rawValue } }

    @State private var mode: Mode = .signIn
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var showPassword = false
    @State private var code = ""
    @State private var recoveryCode = ""
    @State private var recovering = false
    @State private var newWorkspace = ""
    @State private var inviteCode = ""
    @State private var server = ""
    @State private var editingServer = false
    @State private var busy = false
    @State private var error: String?
    @State private var errors = 0
    @State private var successes = 0
    /// CloudClient isn't observable: bumping this re-reads its state after every action.
    @State private var tick = 0

    private var cloud: CloudSync { store.cloud }

    private enum Step: Equatable { case account, recover, mfa, verify, workspace }
    private var step: Step {
        _ = tick
        if cloud.isSignedIn { return cloud.client.needsEmailVerification ? .verify : .workspace }
        if cloud.client.pendingMfa != nil { return .mfa }
        return recovering ? .recover : .account
    }

    var body: some View {
        ZStack {
            MKBackdrop()
            ScrollView {
                VStack(spacing: 22) {
                    hero
                    card
                        .id(step)
                        .transition(.asymmetric(insertion: .move(edge: .trailing).combined(with: .opacity),
                                                removal: .move(edge: .leading).combined(with: .opacity)))
                    footer
                }
                .padding(.horizontal, 20)
                .padding(.vertical, Platform.isPhone ? 24 : 40)
                .frame(maxWidth: 460)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
            .scrollIndicators(.hidden)
        }
        .animation(.spring(response: 0.45, dampingFraction: 0.86), value: step)
        .animation(.spring(response: 0.35, dampingFraction: 0.9), value: mode)
        .animation(.easeInOut(duration: 0.2), value: error)
        .sensoryFeedback(.error, trigger: errors)
        .sensoryFeedback(.success, trigger: successes)
        .onAppear { server = cloud.config.url }
        .task { if cloud.isSignedIn { await refresh() } }
        #if os(macOS)
        .frame(minWidth: 760, minHeight: 680)
        #endif
    }

    // MARK: - Hero

    private var hero: some View {
        VStack(spacing: 14) {
            MKAppMark(size: Platform.isPhone ? 76 : 84)
                .padding(.top, Platform.isPhone ? 18 : 0)
            VStack(spacing: 6) {
                Text("MK Prod").font(.system(size: 30, weight: .bold))
                Text(subtitle)
                    .font(.callout).foregroundStyle(.secondary).multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private var subtitle: String {
        switch step {
        case .account, .recover: "Projects, purchasing and budgets for your team."
        case .mfa: "One more step to keep your account safe."
        case .verify: "Confirm your email to start working with your team."
        case .workspace: cloud.workspaces.isEmpty ? "You're in. Create your first workspace or join your team." : "Welcome back. Choose a workspace to open."
        }
    }

    // MARK: - Card

    @ViewBuilder private var card: some View {
        VStack(alignment: .leading, spacing: 16) {
            switch step {
            case .account: accountStep
            case .recover: recoverStep
            case .mfa: mfaStep
            case .verify: verifyStep
            case .workspace: workspaceStep
            }
            if let error {
                Label(error, systemImage: "exclamationmark.triangle.fill")
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(.red)
                    .padding(.horizontal, 12).padding(.vertical, 10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.red.opacity(0.10), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
    }

    private var accountStep: some View {
        VStack(alignment: .leading, spacing: 14) {
            Picker("", selection: $mode) {
                ForEach(Mode.allCases) { Text($0.rawValue).tag($0) }
            }
            .pickerStyle(.segmented)
            .labelsHidden()
            .controlSize(.large)
            .onChange(of: mode) { error = nil }

            MKFieldGroup {
            if mode == .create {
                MKField(icon: "person", prompt: "Your name", text: $name)
                    .submitLabel(.next)
                    .mkContentType(.name)
                MKRowDivider()
            }
            MKField(icon: "envelope", prompt: "Email", text: $email)
                .submitLabel(.next)
                .mkEmailField()
            MKRowDivider()
            MKField(icon: "lock", prompt: mode == .create ? "Password (10+ characters)" : "Password", text: $password, secure: !showPassword) {
                Button { showPassword.toggle() } label: {
                    Image(systemName: showPassword ? "eye.slash" : "eye").foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(showPassword ? "Hide password" : "Show password")
            }
            .submitLabel(.go)
            .onSubmit { if canSubmitAccount { submitAccount() } }
            .mkContentType(mode == .create ? .newPassword : .password)
            }

            MKPrimaryButton(title: mode.rawValue, busy: busy, enabled: canSubmitAccount) { submitAccount() }
                .padding(.top, 2)

            if mode == .signIn {
                Button("Forgot password?") { error = nil; recovering = true }
                    .font(.subheadline.weight(.medium))
                    .buttonStyle(.borderless)
                    .frame(maxWidth: .infinity)
            }
        }
    }

    private var canSubmitAccount: Bool {
        !busy && email.contains("@") && password.count >= (mode == .create ? 10 : 8)
    }

    private func submitAccount() {
        let e = email.trimmingCharacters(in: .whitespaces)
        if mode == .signIn {
            run({ try await cloud.signIn(email: e, password: password); password = "" }, then: afterSignIn)
        } else {
            let n = name.trimmingCharacters(in: .whitespaces)
            run({ try await cloud.signUp(email: e, password: password, name: n.isEmpty ? e : n); password = "" }, then: afterSignIn)
        }
    }

    private var recoverStep: some View {
        VStack(alignment: .leading, spacing: 14) {
            stepHeader("key.horizontal", "Reset your password", "Use the recovery code you saved when you created your account.")
            MKFieldGroup {
                MKField(icon: "envelope", prompt: "Email", text: $email).mkEmailField()
                MKRowDivider()
                MKField(icon: "key", prompt: "Recovery code", text: $recoveryCode).mkNoAutocorrect()
                MKRowDivider()
                MKField(icon: "lock", prompt: "New password (10+ characters)", text: $password, secure: true).mkContentType(.newPassword)
            }
            MKPrimaryButton(title: "Reset password", busy: busy, enabled: !busy && email.contains("@") && recoveryCode.count >= 20 && password.count >= 10) {
                run({ try await cloud.recover(email: email, code: recoveryCode, newPassword: password); password = ""; recoveryCode = ""; recovering = false }, then: afterSignIn)
            }
            backButton { recovering = false }
        }
    }

    private var mfaStep: some View {
        VStack(alignment: .leading, spacing: 14) {
            stepHeader("lock.shield", "Two-factor sign-in", "Enter the 6-digit code from your authenticator app, or a backup code.")
            MKFieldGroup {
                MKField(icon: "number", prompt: "Code", text: $code)
                    .mkContentType(.oneTimeCode)
            }
            MKPrimaryButton(title: "Continue", busy: busy, enabled: !busy && code.count >= 6) {
                run({ try await cloud.client.completeMfa(code: code); code = ""; password = ""; try await cloud.refreshWorkspaces() }, then: afterSignIn)
            }
            backButton { cloud.client.pendingMfa = nil; code = "" }
        }
    }

    private var verifyStep: some View {
        VStack(alignment: .leading, spacing: 14) {
            stepHeader("envelope.badge", "Check your inbox", "We sent a 6-digit code to \(cloud.email).")
            MKFieldGroup {
                MKField(icon: "number", prompt: "6-digit code", text: $code)
                    .mkContentType(.oneTimeCode)
            }
            MKPrimaryButton(title: "Confirm email", busy: busy, enabled: !busy && code.filter(\.isNumber).count == 6) {
                run({ try await cloud.client.verifyEmail(code: code); code = ""; try await cloud.refreshWorkspaces() }, then: { successes += 1 })
            }
            HStack {
                Button("Send a new code") { run { try await cloud.client.resendVerification() } }
                    .font(.footnote.weight(.semibold)).buttonStyle(.borderless)
                Spacer()
                signOutButton
            }
        }
    }

    private var workspaceStep: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 10) {
                AvatarView(member: store.me, size: 34)
                VStack(alignment: .leading, spacing: 1) {
                    Text("Signed in").font(.caption).foregroundStyle(.secondary)
                    Text(cloud.email).font(.subheadline.weight(.semibold)).lineLimit(1).truncationMode(.middle)
                }
                Spacer()
                signOutButton
            }

            if !cloud.workspaces.isEmpty {
                Text("Your workspaces").font(.footnote.weight(.semibold)).foregroundStyle(.secondary).textCase(.uppercase)
                MKFieldGroup {
                    ForEach(Array(cloud.workspaces.enumerated()), id: \.element.id) { i, ws in
                        if i > 0 { MKRowDivider(inset: 66) }
                        Button { open(ws) } label: {
                            HStack(spacing: 12) {
                                Text(String(ws.name.prefix(1)).uppercased())
                                    .font(.headline.weight(.bold)).foregroundStyle(.white)
                                    .frame(width: 38, height: 38)
                                    .background(MKAppMark.navy, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(ws.name).font(.body.weight(.semibold)).foregroundStyle(.primary)
                                    Text(ws.role.capitalized).font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right").font(.footnote.weight(.semibold)).foregroundStyle(.tertiary)
                            }
                            .padding(.horizontal, 16).padding(.vertical, 11)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(MKPressStyle())
                        .disabled(busy)
                    }
                }
            }

            Text(cloud.workspaces.isEmpty ? "Start a workspace" : "Or start a new one").font(.footnote.weight(.semibold)).foregroundStyle(.secondary).textCase(.uppercase)
            MKFieldGroup {
                MKField(icon: "building.2", prompt: "Workspace name", text: $newWorkspace)
                    .submitLabel(.done)
            }
            MKPrimaryButton(title: "Create workspace", busy: busy, enabled: !busy, prominent: cloud.workspaces.isEmpty) {
                let n = newWorkspace.trimmingCharacters(in: .whitespaces)
                run({ try await cloud.createWorkspace(name: n.isEmpty ? "My workspace" : n); newWorkspace = "" }, then: { successes += 1 })
            }

            Text("Have an invite code?").font(.footnote.weight(.semibold)).foregroundStyle(.secondary).textCase(.uppercase)
            HStack(spacing: 10) {
                MKFieldGroup {
                    MKField(icon: "ticket", prompt: "XXXX-XXXX-XXXX", text: $inviteCode)
                        .mkNoAutocorrect()
                }
                Button("Join") { run({ try await cloud.acceptInvite(code: inviteCode); inviteCode = "" }, then: { successes += 1 }) }
                    .mkSecondaryButton()
                    .disabled(inviteCode.filter { $0.isLetter || $0.isNumber }.count < 12 || busy)
            }
        }
    }

    private func open(_ ws: CloudWorkspace) {
        run({ try await cloud.join(ws) }, then: { successes += 1 })
    }

    // MARK: - Footer

    @ViewBuilder private var footer: some View {
        if step == .account || step == .recover {
            VStack(spacing: 8) {
                if editingServer {
                    HStack(spacing: 10) {
                        MKFieldGroup {
                            MKField(icon: "server.rack", prompt: "https://mkprod.<you>.workers.dev", text: $server)
                                .mkNoAutocorrect()
                        }
                        Button("Save") {
                            let u = server.trimmingCharacters(in: .whitespaces)
                            if u.hasPrefix("https://") || u.hasPrefix("http://127.0.0.1") || u.hasPrefix("http://localhost") {
                                cloud.config = CloudConfig(url: u); editingServer = false; error = nil
                            } else { fail("The server address must start with https://") }
                        }
                        .mkSecondaryButton()
                    }
                    .transition(.opacity.combined(with: .move(edge: .bottom)))
                } else {
                    Button { editingServer = true } label: {
                        Label(URL(string: cloud.config.url)?.host ?? "Set server", systemImage: "server.rack")
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    .buttonStyle(.borderless)
                    .help("Change the MK Prod server (only for teams that run their own)")
                }
                Label("End-to-end encrypted on this \(Platform.isMac ? "Mac" : (Platform.isPhone ? "iPhone" : "iPad"))", systemImage: "lock.fill")
                    .font(.caption).foregroundStyle(.tertiary)
            }
            .animation(.spring(response: 0.35, dampingFraction: 0.9), value: editingServer)
        }
    }

    // MARK: - Pieces

    private func stepHeader(_ icon: String, _ title: String, _ detail: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .font(.title3.weight(.semibold))
                .foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(Color.mkAccent, in: RoundedRectangle(cornerRadius: 13, style: .continuous))
            VStack(alignment: .leading, spacing: 3) {
                Text(title).font(.title3.weight(.bold))
                Text(detail).font(.subheadline).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
            }
        }
    }

    private func backButton(_ action: @escaping () -> Void) -> some View {
        Button { error = nil; action(); tick += 1 } label: {
            Label("Back", systemImage: "chevron.left").font(.footnote.weight(.semibold))
        }
        .buttonStyle(.borderless)
    }

    private var signOutButton: some View {
        Button("Sign out") { cloud.signOut(); error = nil; tick += 1 }
            .font(.footnote.weight(.semibold))
            .buttonStyle(.borderless)
            .foregroundStyle(.red)
    }

    private func fail(_ message: String) {
        error = message
        errors += 1
    }

    private func refresh() async {
        try? await cloud.refreshWorkspaces()
        tick += 1
    }

    private func run(_ work: @escaping () async throws -> Void, then: (() -> Void)? = nil) {
        busy = true
        error = nil
        Task { @MainActor in
            do {
                try await work()
                then?()
            } catch { fail(error.localizedDescription) }
            busy = false
            tick += 1
        }
    }

    private func afterSignIn() {
        tick += 1
        successes += 1
        if let code = cloud.client.newRecoveryCode {
            cloud.client.newRecoveryCode = nil
            showSecret("Save your recovery code",
                       "Your data is end-to-end encrypted. If you forget your password, this code is the only way back in without losing access. Store it in a password manager or print it. It's shown only once.",
                       code)
        }
        // One workspace: open it straight away.
        if !cloud.isConnected, !cloud.client.needsEmailVerification, cloud.workspaces.count == 1, let ws = cloud.workspaces.first {
            open(ws)
        }
    }
}

// MARK: - Reusable MK Glass controls

/// The app mark: navy tile with a white "MK".
struct MKAppMark: View {
    var size: CGFloat = 64
    static let navy = LinearGradient(colors: [Color(hex: "#25324F"), Color(hex: "#101827")], startPoint: .top, endPoint: .bottom)

    var body: some View {
        RoundedRectangle(cornerRadius: size * 0.27, style: .continuous)
            .fill(Self.navy)
            .frame(width: size, height: size)
            .overlay(Text("MK").font(.system(size: size * 0.35, weight: .heavy)).foregroundStyle(.white))
            .shadow(color: .black.opacity(0.18), radius: size * 0.16, y: size * 0.08)
            .accessibilityHidden(true)
    }
}

/// Grouped card that holds field rows (inset-grouped list look).
struct MKFieldGroup<Content: View>: View {
    @ViewBuilder var content: Content
    var body: some View {
        VStack(spacing: 0) { content }
            .background(Color.mkCard, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
    }
}

/// Hairline between rows in an `MKFieldGroup`, inset past the icon.
struct MKRowDivider: View {
    var inset: CGFloat = 46
    var body: some View { Divider().padding(.leading, inset) }
}

/// Text field with an icon in a soft rounded well.
struct MKField<Trailing: View>: View {
    let icon: String
    let prompt: String
    @Binding var text: String
    var secure = false
    @ViewBuilder var trailing: () -> Trailing

    init(icon: String, prompt: String, text: Binding<String>, secure: Bool = false, @ViewBuilder trailing: @escaping () -> Trailing) {
        self.icon = icon
        self.prompt = prompt
        self._text = text
        self.secure = secure
        self.trailing = trailing
    }

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: icon).foregroundStyle(.secondary).frame(width: 20)
            Group {
                if secure { SecureField(prompt, text: $text) } else { TextField(prompt, text: $text) }
            }
            .textFieldStyle(.plain)
            .font(.body)
            trailing()
        }
        .padding(.horizontal, 16)
        .frame(minHeight: 52)
    }
}

extension MKField where Trailing == EmptyView {
    init(icon: String, prompt: String, text: Binding<String>, secure: Bool = false) {
        self.init(icon: icon, prompt: prompt, text: text, secure: secure) { EmptyView() }
    }
}

/// Full-width capsule action: Liquid Glass prominent button on iOS/macOS 26, a filled capsule before.
struct MKPrimaryButton: View {
    let title: String
    var busy = false
    var enabled = true
    var prominent = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            ZStack {
                Text(title).font(.headline).opacity(busy ? 0 : 1)
                if busy { ProgressView().tint(prominent ? .white : nil) }
            }
            .frame(maxWidth: .infinity, minHeight: 30)
        }
        .mkButton(prominent: prominent)
        .tint(prominent ? Color.mkAccent : nil)
        .controlSize(.large)
        .disabled(!enabled)
    }
}

/// Slight shrink while pressed, for custom rows that act as buttons.
struct MKPressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.85 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.7), value: configuration.isPressed)
    }
}

extension View {
    /// Capsule button: glass (prominent = tinted) on iOS/macOS 26, bordered capsule before.
    @ViewBuilder func mkButton(prominent: Bool) -> some View {
        #if compiler(>=6.2)
        if #available(macOS 26.0, iOS 26.0, *) {
            if prominent { self.buttonStyle(.glassProminent).buttonBorderShape(.capsule) } else { self.buttonStyle(.glass).buttonBorderShape(.capsule) }
        } else {
            mkButtonFallback(prominent: prominent)
        }
        #else
        mkButtonFallback(prominent: prominent)
        #endif
    }

    @ViewBuilder private func mkButtonFallback(prominent: Bool) -> some View {
        if prominent { self.buttonStyle(.borderedProminent).buttonBorderShape(.capsule) } else { self.buttonStyle(.bordered).buttonBorderShape(.capsule) }
    }

    /// Secondary capsule button sized to sit next to a field.
    func mkSecondaryButton() -> some View {
        self.font(.subheadline.weight(.semibold)).mkButton(prominent: false).controlSize(.large)
    }

    @ViewBuilder func mkEmailField() -> some View {
        #if os(iOS)
        self.textContentType(.username).keyboardType(.emailAddress).textInputAutocapitalization(.never).autocorrectionDisabled()
        #else
        self.textContentType(.username).autocorrectionDisabled()
        #endif
    }

    @ViewBuilder func mkNoAutocorrect() -> some View {
        #if os(iOS)
        self.textInputAutocapitalization(.characters).autocorrectionDisabled()
        #else
        self.autocorrectionDisabled()
        #endif
    }

    @ViewBuilder func mkContentType(_ kind: MKContentKind) -> some View {
        #if os(iOS)
        switch kind {
        case .name: self.textContentType(.name)
        case .password: self.textContentType(.password)
        case .newPassword: self.textContentType(.newPassword)
        case .oneTimeCode: self.textContentType(.oneTimeCode).keyboardType(.numberPad)
        }
        #else
        switch kind {
        case .name: self.textContentType(.name)
        case .password: self.textContentType(.password)
        case .newPassword: self.textContentType(.newPassword)
        case .oneTimeCode: self.textContentType(.oneTimeCode)
        }
        #endif
    }
}

enum MKContentKind { case name, password, newPassword, oneTimeCode }
