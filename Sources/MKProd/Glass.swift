import SwiftUI

/// MK Glass design system. On macOS 26 the real glass material is used (translucent,
/// refracting what's behind it, with specular edges); earlier systems get a frosted material
/// that reads the same way. Standard controls, toolbars, sidebars and inspectors pick up
/// the system glass automatically from the macOS 26 SDK; these helpers cover our own surfaces.
enum MKGlass {
    static let cardRadius: CGFloat = 14
}

/// Content card: a solid surface on the grouped background (formal style; glass is kept for
/// floating controls: bars, toolbars, sidebars and buttons). `interactive` keeps glass for
/// floating panels such as popovers and the view-only banner.
struct MKCard: ViewModifier {
    var radius: CGFloat = MKGlass.cardRadius
    var tint: Color? = nil
    var interactive = false

    func body(content: Content) -> some View {
        if interactive { glassOrFrosted(content) } else {
            content
                .background {
                    RoundedRectangle(cornerRadius: radius, style: .continuous).fill(Color.mkCard)
                        .overlay { if let tint { RoundedRectangle(cornerRadius: radius, style: .continuous).fill(tint.opacity(0.12)) } }
                }
                .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(Color.primary.opacity(0.06), lineWidth: 0.5))
        }
    }

    @ViewBuilder private func glassOrFrosted(_ content: Content) -> some View {
        #if compiler(>=6.2)
        if #available(macOS 26.0, iOS 26.0, *) {
            content.glassEffect(glass, in: .rect(cornerRadius: radius))
        } else {
            frosted(content)
        }
        #else
        frosted(content)
        #endif
    }

    private func frosted(_ content: Content) -> some View {
        content
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: radius, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).strokeBorder(Color.primary.opacity(0.07)))
            .shadow(color: .black.opacity(0.06), radius: 10, y: 4)
    }

    #if compiler(>=6.2)
    @available(macOS 26.0, iOS 26.0, *)
    private var glass: Glass {
        var g: Glass = .regular
        if let tint { g = g.tint(tint) }
        if interactive { g = g.interactive() }
        return g
    }
    #endif
}

extension View {
    /// MK Glass card surface (see `MKCard`).
    func mkCard(radius: CGFloat = MKGlass.cardRadius, tint: Color? = nil, interactive: Bool = false) -> some View {
        modifier(MKCard(radius: radius, tint: tint, interactive: interactive))
    }

    /// Full-bleed reading surface (inspector, editors): a thin frosted layer over the backdrop.
    func mkSurface() -> some View {
        background(.ultraThinMaterial)
    }
}

/// Page background: the plain grouped background (light grey / black), as in Apple's own apps.
struct MKBackdrop: View {
    var body: some View {
        Color.mkGrouped
            .ignoresSafeArea()
            .allowsHitTesting(false)
    }
}

extension Color {
    /// The one accent colour (formal blue). Also the app's AccentColor asset on iOS.
    static let mkAccent = Color(hex: "#0A64D8")
    #if os(macOS)
    static let mkGrouped = Color(nsColor: .windowBackgroundColor)
    static let mkCard = Color(nsColor: .controlBackgroundColor)
    #else
    static let mkGrouped = Color(uiColor: .systemGroupedBackground)
    static let mkCard = Color(uiColor: .secondarySystemGroupedBackground)
    #endif
}
