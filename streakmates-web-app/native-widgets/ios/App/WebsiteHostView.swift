// SOURCE ONLY: Not compiled or verified with Xcode.
import SwiftUI
import WebKit
import WidgetKit

private let streakmatesWebsite = URL(string: "https://tracker-37e6e.web.app/")!

struct WebsiteHostView: UIViewRepresentable {
    func makeCoordinator() -> BridgeCoordinator {
        BridgeCoordinator()
    }

    func makeUIView(context: Context) -> WKWebView {
        let controller = WKUserContentController()
        controller.add(context.coordinator, name: "streakmatesWidget")

        let configuration = WKWebViewConfiguration()
        configuration.userContentController = controller

        let webView = WKWebView(frame: .zero, configuration: configuration)
        webView.load(URLRequest(url: streakmatesWebsite))
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {}

    final class BridgeCoordinator: NSObject, WKScriptMessageHandler {
        func userContentController(
            _ userContentController: WKUserContentController,
            didReceive message: WKScriptMessage
        ) {
            guard message.frameInfo.securityOrigin.protocol == "https",
                  message.frameInfo.securityOrigin.host == "tracker-37e6e.web.app",
                  let object = message.body as? [String: Any],
                  let loggedIn = object["loggedIn"] as? Bool,
                  let defaults = UserDefaults(suiteName: WidgetStorage.appGroupIdentifier) else {
                return
            }

            if !loggedIn {
                defaults.removeObject(forKey: WidgetStorage.payloadKey)
                WidgetCenter.shared.reloadAllTimelines()
                return
            }

            guard let data = try? JSONSerialization.data(withJSONObject: object, options: [.sortedKeys]),
                  let payload = try? JSONDecoder().decode(WidgetPayload.self, from: data),
                  payload.version == 1,
                  payload.loggedIn else {
                return
            }

            defaults.set(data, forKey: WidgetStorage.payloadKey)
            WidgetCenter.shared.reloadAllTimelines()
        }
    }
}