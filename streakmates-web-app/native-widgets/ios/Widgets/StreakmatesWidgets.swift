// SOURCE ONLY: Not compiled or verified with Xcode.
import SwiftUI
import WidgetKit

private struct StreakmatesEntry: TimelineEntry {
    let date: Date
    let payload: WidgetPayload?
}

private struct StreakmatesProvider: TimelineProvider {
    func placeholder(in context: Context) -> StreakmatesEntry {
        StreakmatesEntry(date: Date(), payload: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (StreakmatesEntry) -> Void) {
        completion(StreakmatesEntry(date: Date(), payload: WidgetPayloadStore.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<StreakmatesEntry>) -> Void) {
        let entry = StreakmatesEntry(date: Date(), payload: WidgetPayloadStore.load())
        completion(Timeline(entries: [entry], policy: .after(Date().addingTimeInterval(60 * 60))))
    }
}

private struct MonthCalendarWidgetView: View {
    let payload: WidgetPayload?
    private let columns = Array(repeating: GridItem(.flexible(), spacing: 2), count: 7)

    var body: some View {
        VStack(alignment: .leading, spacing: 5) {
            if let payload = payload, let monthDate = monthStart(payload.month) {
                HStack {
                    Text(monthTitle(monthDate)).font(.headline)
                    Spacer(minLength: 4)
                    Text(payload.groupName.isEmpty ? payload.username : payload.groupName)
                        .font(.caption2).lineLimit(1)
                }
                LazyVGrid(columns: columns, spacing: 3) {
                    ForEach(0..<7, id: \.self) { index in
                        Text(weekdayLabels()[index]).font(.system(size: 9, weight: .semibold)).foregroundStyle(.secondary)
                    }
                    ForEach(0..<42, id: \.self) { index in
                        calendarCell(index: index, payload: payload, monthDate: monthDate)
                    }
                }
            } else {
                Text("Streakmates").font(.headline)
                Spacer()
                Text("Sign in to see your calendar.").font(.caption).foregroundStyle(.secondary)
                Spacer()
            }
        }
        .padding(12)
    }

    @ViewBuilder
    private func calendarCell(index: Int, payload: WidgetPayload, monthDate: Date) -> some View {
        let calendar = Calendar.current
        let days = calendar.range(of: .day, in: .month, for: monthDate)?.count ?? 0
        let firstWeekday = calendar.component(.weekday, from: monthDate)
        let leading = (firstWeekday - calendar.firstWeekday + 7) % 7
        let day = index - leading + 1
        if day > 0 && day <= days {
            let iso = String(format: "%04d-%02d-%02d", calendar.component(.year, from: monthDate), calendar.component(.month, from: monthDate), day)
            let items = payload.calendar.filter { $0.date == iso }
            VStack(spacing: 1) {
                Text("\(day)")
                    .font(.system(size: 10, weight: iso == payload.today ? .bold : .regular))
                    .foregroundStyle(iso == payload.today ? Color.white : Color.primary)
                    .frame(width: 17, height: 17)
                    .background(iso == payload.today ? Color.accentColor : Color.clear, in: Circle())
                Circle()
                    .fill(items.contains(where: { $0.complete }) ? Color.green : (items.isEmpty ? Color.clear : Color.orange))
                    .frame(width: 3, height: 3)
            }
            .frame(maxWidth: .infinity, minHeight: 21)
        } else {
            Color.clear.frame(maxWidth: .infinity, minHeight: 21)
        }
    }

    private func monthStart(_ value: String) -> Date? {
        let parts = value.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 2 else { return nil }
        return Calendar.current.date(from: DateComponents(year: parts[0], month: parts[1], day: 1))
    }

    private func monthTitle(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateFormat = "LLLL yyyy"
        return formatter.string(from: date)
    }

    private func weekdayLabels() -> [String] {
        let symbols = DateFormatter().veryShortStandaloneWeekdaySymbols
        let start = max(0, min(symbols.count - 1, Calendar.current.firstWeekday - 1))
        return Array(symbols.dropFirst(start)) + Array(symbols.prefix(start))
    }
}

private struct TodaysGoalsWidgetView: View {
    let payload: WidgetPayload?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let payload = payload {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Today's goals").font(.headline)
                        Text(payload.groupName.isEmpty ? payload.username : payload.groupName)
                            .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                    Spacer()
                    let goals = todaysGoals(payload)
                    Text("\(goals.filter { $0.total > 0 && $0.done >= $0.total }.count)/\(goals.count)")
                        .font(.caption.weight(.semibold)).foregroundStyle(.secondary)
                }
                let goals = todaysGoals(payload)
                if goals.isEmpty {
                    Text("No goals for today.").font(.caption).foregroundStyle(.secondary)
                    Spacer(minLength: 0)
                } else {
                    ForEach(goals.prefix(4)) { goal in
                        HStack(spacing: 7) {
                            Image(systemName: goal.total > 0 && goal.done >= goal.total ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(goal.total > 0 && goal.done >= goal.total ? Color.green : Color.secondary)
                            Text(goal.title).font(.caption).lineLimit(1)
                            Spacer(minLength: 2)
                            Text("\(goal.done)/\(goal.total)").font(.caption2).foregroundStyle(.secondary)
                        }
                    }
                    if goals.count > 4 {
                        Text("+\(goals.count - 4) more").font(.caption2).foregroundStyle(.secondary)
                    }
                    Spacer(minLength: 0)
                }
            } else {
                Text("Today's goals").font(.headline)
                Spacer()
                Text("Sign in to see your goals.").font(.caption).foregroundStyle(.secondary)
                Spacer()
            }
        }
        .padding(12)
    }

    private func todaysGoals(_ payload: WidgetPayload) -> [WidgetGoal] {
        payload.goals.filter { $0.date == payload.today }
    }
}

struct StreakmatesCalendarMonthWidget: Widget {
    let kind = "StreakmatesCalendarMonthWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: StreakmatesProvider()) { entry in
            MonthCalendarWidgetView(payload: entry.payload)
        }
        .configurationDisplayName("Streakmates Calendar")
        .description("A month view of your Streakmates calendar.")
        .supportedFamilies([.systemMedium, .systemLarge])
    }
}

struct StreakmatesTodaysGoalsWidget: Widget {
    let kind = "StreakmatesTodaysGoalsWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: StreakmatesProvider()) { entry in
            TodaysGoalsWidgetView(payload: entry.payload)
        }
        .configurationDisplayName("Today's Goals")
        .description("See your goals scheduled for today.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

@main
struct StreakmatesWidgets: WidgetBundle {
    var body: some Widget {
        StreakmatesCalendarMonthWidget()
        StreakmatesTodaysGoalsWidget()
    }
}