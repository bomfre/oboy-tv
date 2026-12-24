import AVKit
import Combine
import SwiftUI
import UIKit
import ComposeApp

private let oboyBackgroundColor = UIColor(
    red: 0.051,
    green: 0.051,
    blue: 0.051,
    alpha: 1.0
)

private enum OboyComposeHost {
    static let registerPlayerBridge: Void = {
        OboyPlayerRegistration.register()
        AudioSyncNativeRegistration.register()
    }()

    static func wrap(
        _ contentController: UIViewController,
        backgroundColor: UIColor = oboyBackgroundColor,
        verticalBar: VerticalBar? = nil,
        hinge: Hinge? = nil
    ) -> RootComposeViewController {
        _ = registerPlayerBridge
        contentController.view.backgroundColor = backgroundColor
        return RootComposeViewController(
            contentController: contentController,
            backgroundColor: backgroundColor,
            verticalBar: verticalBar,
            hinge: hinge
        )
    }
}

/// A navigation-neutral container for Compose. The MPV player is nested below the
/// Compose controller, so UIKit's immersive-system-UI queries need to be forwarded
/// to the deepest child that requests them.
final class RootComposeViewController: UIViewController {
    private let contentController: UIViewController
    private let backgroundColor: UIColor
    private let verticalBar: VerticalBar?
    private let hinge: Hinge?
    private var leadingConstraint: NSLayoutConstraint?
    private var trailingConstraint: NSLayoutConstraint?
    private var isHalfOpen = false
    private var foldBoundsSize = CGSize.zero

    init(
        contentController: UIViewController,
        backgroundColor: UIColor,
        verticalBar: VerticalBar?,
        hinge: Hinge?
    ) {
        self.contentController = contentController
        self.backgroundColor = backgroundColor
        self.verticalBar = verticalBar
        self.hinge = hinge
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func viewDidLoad() {
        super.viewDidLoad()

        view.backgroundColor = backgroundColor
        view.isOpaque = backgroundColor != .clear
        contentController.view.backgroundColor = backgroundColor

        addChild(contentController)
        view.addSubview(contentController.view)
        contentController.view.translatesAutoresizingMaskIntoConstraints = false
        let leadingConstraint = contentController.view.leadingAnchor.constraint(equalTo: view.leadingAnchor)
        let trailingConstraint = contentController.view.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        NSLayoutConstraint.activate([
            contentController.view.topAnchor.constraint(equalTo: view.topAnchor),
            contentController.view.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            leadingConstraint,
            trailingConstraint,
        ])
        self.leadingConstraint = leadingConstraint
        self.trailingConstraint = trailingConstraint
#if compiler(>=6.4) // The fold and side bar APIs came with Xcode 27.
        if #available(iOS 27.1, *) {
            registerForTraitChanges(UITraitCollection.systemTraitsAffectingVerticalBarEdge) {
                (controller: RootComposeViewController, _: UITraitCollection) in
                controller.updateVerticalBar()
            }
            if hinge != nil {
                view.addInteraction(UIHingeInteraction { [weak self] _, update in
                    self?.isHalfOpen = update.hinge?.status == .partiallyOpen
                    self?.updateFold()
                })
            }
        }
#endif
        contentController.didMove(toParent: self)
    }

    override func viewSafeAreaInsetsDidChange() {
        super.viewSafeAreaInsetsDidChange()
        updateVerticalBar()
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        guard view.bounds.size != foldBoundsSize else { return }
        foldBoundsSize = view.bounds.size
        updateFold()
    }

    private func updateFold() {
        guard let hinge else { return }
#if compiler(>=6.4)
        guard #available(iOS 27.1, *), isHalfOpen,
              let fold = view.reservedRegions(kind: .division).first(where: { $0.frame.width > $0.frame.height })
        else {
            hinge.clear()
            return
        }
        hinge.update(top: Double(fold.frame.minY), bottom: Double(fold.frame.maxY))
#else
        hinge.clear()
#endif
    }

    private func updateVerticalBar() {
        let insets = verticalBarInsets
        if let verticalBar {
            let safeArea = sideSafeAreaInsets
            verticalBar.update(
                start: Double(insets.leading),
                end: Double(insets.trailing),
                safeStart: Double(safeArea.leading),
                safeEnd: Double(safeArea.trailing)
            )
        } else {
            leadingConstraint?.constant = insets.leading
            trailingConstraint?.constant = -insets.trailing
        }
    }

    private var verticalBarInsets: NSDirectionalEdgeInsets {
#if compiler(>=6.4)
        guard #available(iOS 27.1, *) else { return .zero }
        let insets = view.safeAreaInsets
        let isRightToLeft = view.effectiveUserInterfaceLayoutDirection == .rightToLeft
        switch traitCollection.verticalBarEdge {
        case .leading:
            return NSDirectionalEdgeInsets(top: 0, leading: isRightToLeft ? insets.right : insets.left, bottom: 0, trailing: 0)
        case .trailing:
            return NSDirectionalEdgeInsets(top: 0, leading: 0, bottom: 0, trailing: isRightToLeft ? insets.left : insets.right)
        default:
            return .zero
        }
#else
        return .zero
#endif
    }

    private var sideSafeAreaInsets: NSDirectionalEdgeInsets {
        let insets = view.safeAreaInsets
        let isRightToLeft = view.effectiveUserInterfaceLayoutDirection == .rightToLeft
        return NSDirectionalEdgeInsets(
            top: 0,
            leading: isRightToLeft ? insets.right : insets.left,
            bottom: 0,
            trailing: isRightToLeft ? insets.left : insets.right
        )
    }

    override var childForHomeIndicatorAutoHidden: UIViewController? {
        nil
    }

    override var childForScreenEdgesDeferringSystemGestures: UIViewController? {
        nil
    }

    override var childForStatusBarHidden: UIViewController? {
        nil
    }

    override var prefersHomeIndicatorAutoHidden: Bool {
        SystemUI.shared.activePlayer?.prefersHomeIndicatorAutoHidden
            ?? immersiveController(in: contentController)?.prefersHomeIndicatorAutoHidden
            ?? false
    }

    override var preferredScreenEdgesDeferringSystemGestures: UIRectEdge {
        SystemUI.shared.activePlayer?.preferredScreenEdgesDeferringSystemGestures
            ?? immersiveController(in: contentController)?.preferredScreenEdgesDeferringSystemGestures
            ?? []
    }

    override var prefersStatusBarHidden: Bool {
        SystemUI.shared.activePlayer?.prefersStatusBarHidden
            ?? immersiveController(in: contentController)?.prefersStatusBarHidden
            ?? false
    }

    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation {
        .fade
    }

    func refreshImmersiveSystemUI() {
        setNeedsUpdateOfHomeIndicatorAutoHidden()
        setNeedsUpdateOfScreenEdgesDeferringSystemGestures()
        setNeedsStatusBarAppearanceUpdate()
    }

    private func immersiveController(in controller: UIViewController?) -> UIViewController? {
        guard let controller else { return nil }

        if controller.prefersHomeIndicatorAutoHidden ||
            !controller.preferredScreenEdgesDeferringSystemGestures.isEmpty ||
            controller.prefersStatusBarHidden {
            return controller
        }

        if let presented = immersiveController(in: controller.presentedViewController) {
            return presented
        }

        for child in controller.children.reversed() {
            if let immersiveChild = immersiveController(in: child) {
                return immersiveChild
            }
        }

        return nil
    }
}

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let verticalBar = VerticalBar()
        let hinge = Hinge()
        return OboyComposeHost.wrap(
            MainViewControllerKt.MainViewController(verticalBar: verticalBar, hinge: hinge),
            verticalBar: verticalBar,
            hinge: hinge
        )
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// The tabs of the app, in the order of the tab bar. Raw values match the shared code's names.
enum OboyAppTab: String, CaseIterable {
    case home = "Home"
    case liveTv = "LiveTv"
    case music = "Music"
    case library = "Library"
    case settings = "Settings"

    var iconAssetName: String {
        switch self {
        case .home: return "OboyTabHome"
        case .liveTv: return "OboyTabLiveTv"
        case .music: return "OboyTabMusic"
        case .library: return "OboyTabLibrary"
        case .settings: return "OboyTabProfile"
        }
    }

    var fallbackSystemImage: String {
        switch self {
        case .home: return "house.fill"
        case .liveTv: return "tv"
        case .music: return "music.note.list"
        case .library: return "rectangle.stack.fill"
        case .settings: return "person.crop.circle.fill"
        }
    }

    private var titleKey: String? {
        switch self {
        case .home: return "OboyNativeTabTitleHome"
        case .liveTv, .music: return nil
        case .library: return "OboyNativeTabTitleLibrary"
        case .settings: return "OboyNativeTabTitleProfile"
        }
    }

    /// The name in the app's language, as the shared code last published it.
    var title: String {
        titleKey.flatMap { UserDefaults.standard.string(forKey: $0) }
            ?? (self == .liveTv ? "Live TV" : rawValue)
    }
}

private enum OboyNativeTabIcon {
    private static let legacyStaticIconSize = CGSize(width: 25, height: 25)

    static func image(for tab: OboyAppTab) -> UIImage {
        if let asset = UIImage(named: tab.iconAssetName) {
            return UIGraphicsImageRenderer(size: legacyStaticIconSize).image { _ in
                asset
                    .withRenderingMode(.alwaysOriginal)
                    .draw(in: CGRect(origin: .zero, size: legacyStaticIconSize))
            }.withRenderingMode(.alwaysTemplate)
        }

        return (UIImage(systemName: tab.fallbackSystemImage) ?? UIImage())
            .withRenderingMode(.alwaysTemplate)
    }

    static func profileAvatar(
        name: String?,
        avatarColor: UIColor?,
        backgroundColor: UIColor?,
        avatarImage: UIImage?,
        selected: Bool,
        accent: UIColor
    ) -> UIImage {
        guard name != nil || avatarColor != nil || avatarImage != nil else {
            return image(for: .settings)
        }

        let size = CGSize(width: 28, height: 28)
        let baseColor = avatarColor
            ?? UIColor(red: 30 / 255, green: 136 / 255, blue: 229 / 255, alpha: 1)
        let fillColor = backgroundColor ?? baseColor.withAlphaComponent(0.15)
        let borderColor = selected ? accent : baseColor.withAlphaComponent(0.5)
        let initial = name?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .prefix(1)
            .uppercased() ?? ""

        return UIGraphicsImageRenderer(size: size).image { _ in
            let rect = CGRect(origin: .zero, size: size).insetBy(dx: 1, dy: 1)
            fillColor.setFill()
            UIBezierPath(ovalIn: rect).fill()

            if let avatarImage {
                UIBezierPath(ovalIn: rect).addClip()
                drawAspectFill(image: avatarImage, in: rect)
            } else if !initial.isEmpty {
                let font = UIFont.systemFont(ofSize: size.height * 0.45, weight: .bold)
                let attributes: [NSAttributedString.Key: Any] = [
                    .font: font,
                    .foregroundColor: baseColor,
                ]
                let textSize = initial.size(withAttributes: attributes)
                initial.draw(
                    at: CGPoint(
                        x: rect.midX - textSize.width / 2,
                        y: rect.midY - textSize.height / 2
                    ),
                    withAttributes: attributes
                )
            } else {
                image(for: .settings)
                    .withTintColor(baseColor, renderingMode: .alwaysOriginal)
                    .draw(in: rect.insetBy(dx: 5.5, dy: 5.5))
            }

            borderColor.setStroke()
            let borderPath = UIBezierPath(ovalIn: rect.insetBy(dx: 0.75, dy: 0.75))
            borderPath.lineWidth = 1.5
            borderPath.stroke()
        }.withRenderingMode(.alwaysOriginal)
    }

    private static func drawAspectFill(image: UIImage, in rect: CGRect) {
        guard image.size.width > 0, image.size.height > 0 else { return }
        let scale = max(rect.width / image.size.width, rect.height / image.size.height)
        let drawSize = CGSize(width: image.size.width * scale, height: image.size.height * scale)
        image.draw(
            in: CGRect(
                x: rect.midX - drawSize.width / 2,
                y: rect.midY - drawSize.height / 2,
                width: drawSize.width,
                height: drawSize.height
            )
        )
    }
}

final class NativeTabIconStore: ObservableObject {
    private static let chromeDidChange = Notification.Name("OboyNativeTabChromeDidChange")
    private static let accentKey = "OboyNativeTabAccentColor"
    private static let profileNameKey = "OboyNativeProfileName"
    private static let profileColorKey = "OboyNativeProfileAvatarColor"
    private static let profileURLKey = "OboyNativeProfileAvatarURL"
    private static let profileBackgroundKey = "OboyNativeProfileAvatarBackgroundColor"

    private static let visibleKey = "OboyNativeTabBarVisible"
    private static let enabledKey = "OboyLiquidGlassNativeTabBarEnabled"
    private static let selectedTabKey = "OboyNativeSelectedTab"

    @Published private(set) var revision = 0
    @Published private(set) var isTabBarVisible = false
    /// Nil on Search, which has no tab of its own.
    @Published private(set) var selectedTab: OboyAppTab? = .home
    @Published private(set) var accentColor = UIColor(
        red: 0.96,
        green: 0.96,
        blue: 0.96,
        alpha: 1
    )

    private var observer: NSObjectProtocol?
    private var profileAvatarURL: String?
    private var profileAvatarImage: UIImage?
    private var profileAvatarTask: URLSessionDataTask?

    init() {
        UITabBar.appearance().unselectedItemTintColor = UIColor(
            red: 150 / 255,
            green: 156 / 255,
            blue: 163 / 255,
            alpha: 1
        )
        observer = NotificationCenter.default.addObserver(
            forName: Self.chromeDidChange,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            self?.reload()
        }
        // Left over from the last run; the app shows the bar again once Home is ready.
        UserDefaults.standard.set(false, forKey: Self.visibleKey)
        reload()
    }

    deinit {
        if let observer {
            NotificationCenter.default.removeObserver(observer)
        }
        profileAvatarTask?.cancel()
    }

    func image(for tab: OboyAppTab, selected: Bool) -> UIImage {
        guard tab == .settings else {
            return OboyNativeTabIcon.image(for: tab)
        }

        let defaults = UserDefaults.standard
        return OboyNativeTabIcon.profileAvatar(
            name: defaults.string(forKey: Self.profileNameKey),
            avatarColor: UIColor(hexString: defaults.string(forKey: Self.profileColorKey)),
            backgroundColor: UIColor(hexString: defaults.string(forKey: Self.profileBackgroundKey)),
            avatarImage: profileAvatarImage,
            selected: selected,
            accent: accentColor
        )
    }

    private func reload() {
        let defaults = UserDefaults.standard
        isTabBarVisible = defaults.bool(forKey: Self.visibleKey) && defaults.bool(forKey: Self.enabledKey)
        selectedTab = OboyAppTab(rawValue: defaults.string(forKey: Self.selectedTabKey) ?? OboyAppTab.home.rawValue)
        accentColor = UIColor(hexString: defaults.string(forKey: Self.accentKey))
            ?? UIColor(red: 0.96, green: 0.96, blue: 0.96, alpha: 1)

        let nextURL = defaults.string(forKey: Self.profileURLKey)
        guard nextURL != profileAvatarURL else {
            revision &+= 1
            return
        }

        profileAvatarTask?.cancel()
        profileAvatarTask = nil
        profileAvatarURL = nextURL
        profileAvatarImage = nil
        revision &+= 1

        guard let nextURL, let url = URL(string: nextURL) else { return }
        profileAvatarTask = URLSession.shared.dataTask(with: url) { [weak self] data, _, _ in
            guard let data, let image = UIImage(data: data) else { return }
            DispatchQueue.main.async {
                guard let self, self.profileAvatarURL == nextURL else { return }
                self.profileAvatarImage = image
                self.revision &+= 1
            }
        }
        profileAvatarTask?.resume()
    }
}

/// The system tab bar over the app: on iOS 26 and newer it is Apple's own Liquid Glass.
struct SystemTabBar: UIViewRepresentable {
    @ObservedObject var store: NativeTabIconStore

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIView(context: Context) -> UITabBar {
        let bar = UITabBar()
        bar.items = OboyAppTab.allCases.enumerated().map { index, tab in
            let item = UITabBarItem(title: tab.title, image: nil, tag: index)
            item.accessibilityIdentifier = "tab-\(tab.rawValue)"
            return item
        }
        bar.delegate = context.coordinator
        return bar
    }

    func updateUIView(_ bar: UITabBar, context: Context) {
        _ = store.revision
        bar.tintColor = store.accentColor
        if store.selectedTab == nil { bar.selectedItem = nil }
        for (index, tab) in OboyAppTab.allCases.enumerated() {
            guard let item = bar.items?[index] else { continue }
            if item.title != tab.title { item.title = tab.title }
            item.image = store.image(for: tab, selected: false)
            item.selectedImage = store.image(for: tab, selected: true)
            if store.selectedTab == tab, bar.selectedItem !== item { bar.selectedItem = item }
        }
    }

    final class Coordinator: NSObject, UITabBarDelegate {
        func tabBar(_ tabBar: UITabBar, didSelect item: UITabBarItem) {
            NativeTabBridgeKt.nativeTabSelect(tabName: OboyAppTab.allCases[item.tag].rawValue)
        }
    }
}

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    @ObservedObject private var systemUI = SystemUI.shared
    @StateObject private var tabIcons = NativeTabIconStore()

    var body: some View {
        ZStack(alignment: .bottom) {
            ComposeView()
                .ignoresSafeArea(.all)
            // Hidden rather than removed: a new bar measures its labels before it has a width and cuts "Live TV" short.
            SystemTabBar(store: tabIcons)
                .fixedSize(horizontal: false, vertical: true)
                .ignoresSafeArea(.keyboard)
                .offset(y: tabIcons.isTabBarVisible ? 0 : 120)
                .opacity(tabIcons.isTabBarVisible ? 1 : 0)
                .allowsHitTesting(tabIcons.isTabBarVisible)
                .accessibilityHidden(!tabIcons.isTabBarVisible)
        }
        .animation(.easeInOut(duration: 0.25), value: tabIcons.isTabBarVisible)
        .accessibilityHidden(systemUI.pictureInPictureMessage != nil)
        .allowsHitTesting(systemUI.pictureInPictureMessage == nil)
        .persistentSystemOverlays(systemUI.isPlayerImmersive ? .hidden : .automatic)
        .statusBarHidden(systemUI.isPlayerImmersive)
        .overlay {
            if let message = systemUI.pictureInPictureMessage {
                Color.black
                    .ignoresSafeArea()
                    .overlay {
                        VStack(spacing: 16) {
                            Image(uiImage: AVPictureInPictureController.pictureInPictureButtonStartImage)
                                .renderingMode(.template)
                                .resizable()
                                .scaledToFit()
                                .frame(width: 96, height: 72)
                                .accessibilityHidden(true)
                            Text(message)
                                .font(.body)
                                .multilineTextAlignment(.center)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .foregroundStyle(.gray)
                        .padding(24)
                        .accessibilityElement(children: .combine)
                    }
            }
        }
        .onChange(of: scenePhase) { phase in
            if phase == .active {
                DispatchQueue.main.async {
                    NotificationCenter.default.post(name: playerSceneDidActivateNotification, object: nil)
                }
            }
        }
    }
}

private extension UIColor {
    convenience init?(hexString: String?) {
        guard var value = hexString?.trimmingCharacters(in: .whitespacesAndNewlines),
              !value.isEmpty else {
            return nil
        }
        if value.hasPrefix("#") {
            value.removeFirst()
        }
        guard value.count == 6, let rgb = UInt64(value, radix: 16) else {
            return nil
        }
        self.init(
            red: CGFloat((rgb >> 16) & 0xFF) / 255,
            green: CGFloat((rgb >> 8) & 0xFF) / 255,
            blue: CGFloat(rgb & 0xFF) / 255,
            alpha: 1
        )
    }
}
