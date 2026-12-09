// SOURCE ONLY: Not compiled or verified with Xcode.
import Foundation

enum WidgetStorage {
    static let appGroupIdentifier = "group.com.streakmates.app"
    static let payloadKey = "widget_payload"
}

struct WidgetPayload: Codable {
    let version: Int
    let loggedIn: Bool
    let username: String
    let groupName: String
    let today: String
    let month: String
    let goals: [WidgetGoal]
    let calendar: [WidgetCalendarItem]
}

struct WidgetGoal: Codable, Identifiable {
    let id: String
    let title: String
    let date: String
    let done: Int
    let total: Int
    let type: String
}

struct WidgetCalendarItem: Codable {
    let date: String
    let title: String
    let type: String
    let complete: Bool
}

enum WidgetPayloadStore {
    static func load() -> WidgetPayload? {
        guard let defaults = UserDefaults(suiteName: WidgetStorage.appGroupIdentifier),
              let data = defaults.data(forKey: WidgetStorage.payloadKey),
              let payload = try? JSONDecoder().decode(WidgetPayload.self, from: data),
              payload.version == 1,
              payload.loggedIn else {
            return nil
        }
        return payload
    }
}