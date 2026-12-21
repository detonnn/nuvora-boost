import Foundation

@MainActor
final class HistoryStore: ObservableObject {
    @Published private(set) var records: [HistoryRecord] = []
    private let key = "nuvora_ios_history_v1"

    init() {
        load()
    }

    func add(_ record: HistoryRecord) {
        records.insert(record, at: 0)
        if records.count > 100 { records = Array(records.prefix(100)) }
        save()
    }

    func clear() {
        records = []
        UserDefaults.standard.removeObject(forKey: key)
    }

    private func load() {
        guard let data = UserDefaults.standard.data(forKey: key),
              let decoded = try? JSONDecoder().decode([HistoryRecord].self, from: data) else { return }
        records = decoded
    }

    private func save() {
        if let data = try? JSONEncoder().encode(records) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }
}
