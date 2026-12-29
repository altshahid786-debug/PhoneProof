import SwiftUI
import PhoneProofCore

struct DiagnosticCentreView: View {
    @EnvironmentObject private var viewModel: AppViewModel
    let bundleId: String

    @State private var selectedCategory: TestCategory? = nil
    @State private var editingResult: DiagnosticResult? = nil

    var body: some View {
        Group {
            if let bundle = viewModel.bundle(withId: bundleId) {
                let completedCount = bundle.results.filter { $0.status != .notTested }.count
                let totalCount = max(bundle.results.count, 1)
                let filtered = bundle.results.filter { selectedCategory == nil || $0.category == selectedCategory }

                VStack(spacing: 0) {
                    // Progress + quick controller reference tools
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("\(completedCount) / \(bundle.results.count) recorded or N/A")
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(PhoneProofTheme.textSecondary)
                            Spacer()
                            HStack(spacing: 8) {
                                NavigationLink("Display Ref") { DisplayReferenceView() }
                                    .font(.caption.weight(.semibold))
                                NavigationLink("Audio Ref") { AudioReferenceView() }
                                    .font(.caption.weight(.semibold))
                            }
                        }
                        ProgressView(value: Double(completedCount), total: Double(totalCount))
                            .tint(PhoneProofTheme.primary)

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                filterChip(title: "All", isSelected: selectedCategory == nil) {
                                    selectedCategory = nil
                                }
                                ForEach(TestCategory.allCases) { cat in
                                    filterChip(title: cat.displayName, isSelected: selectedCategory == cat) {
                                        selectedCategory = cat
                                    }
                                }
                            }
                        }
                    }
                    .padding(14)
                    .background(PhoneProofTheme.surface)

                    List(filtered) { result in
                        Button {
                            editingResult = result
                        } label: {
                            HStack(alignment: .top, spacing: 10) {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(result.testName)
                                        .font(.subheadline.weight(.medium))
                                        .foregroundStyle(PhoneProofTheme.textPrimary)
                                    Text("\(result.category.displayName)  •  \(result.testMethod.displayLabel)")
                                        .font(.caption2)
                                        .foregroundStyle(PhoneProofTheme.textMuted)
                                    if !result.actualValue.isEmpty {
                                        Text(result.actualValue)
                                            .font(.caption)
                                            .foregroundStyle(PhoneProofTheme.textSecondary)
                                    }
                                }
                                Spacer()
                                StatusPill(status: result.status)
                            }
                            .padding(.vertical, 4)
                        }
                        .listRowBackground(PhoneProofTheme.canvas)
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                    .background(PhoneProofTheme.canvas)
                }
                .navigationTitle("Diagnostic Checklist")
                .navigationBarTitleDisplayMode(.inline)
                .sheet(item: $editingResult) { result in
                    ResultEditorSheet(result: result) { newStatus, actualValue, notes in
                        viewModel.updateResult(
                            bundleId: bundleId,
                            resultId: result.resultId,
                            status: newStatus,
                            actualValue: actualValue,
                            notes: notes
                        )
                    }
                }
            } else {
                ContentUnavailableView("Inspection Not Found", systemImage: "doc.questionmark")
                    .background(PhoneProofTheme.canvas)
            }
        }
    }

    private func filterChip(title: String, isSelected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.caption.weight(.semibold))
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .foregroundStyle(isSelected ? PhoneProofTheme.onPrimary : PhoneProofTheme.textSecondary)
                .background(
                    isSelected ? PhoneProofTheme.primary : PhoneProofTheme.surfaceElevated,
                    in: Capsule()
                )
        }
    }
}

private struct ResultEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    let result: DiagnosticResult
    let onSave: (TestStatus, String, String) -> Void

    @State private var status: TestStatus
    @State private var actualValue: String
    @State private var notes: String

    init(result: DiagnosticResult, onSave: @escaping (TestStatus, String, String) -> Void) {
        self.result = result
        self.onSave = onSave
        _status = State(initialValue: result.status)
        _actualValue = State(initialValue: result.actualValue)
        _notes = State(initialValue: result.technicianNotes)
    }

    private var definition: DiagnosticTestDefinition? {
        DiagnosticTestCatalog.all.first { $0.id == result.testId }
    }

    var body: some View {
        NavigationStack {
            Form {
                if let def = definition {
                    Section("Guidance") {
                        Text(def.guidance)
                            .font(.subheadline)
                        Text(def.limitationNote)
                            .font(.caption)
                            .foregroundStyle(PhoneProofTheme.warning)
                    }
                }

                if result.status == .unavailable && definition?.requiresAdb == true {
                    Section {
                        Text("This check normally requires authorized USB/ADB on an Android controller. Only change status if you performed a legitimate manual observation and document the source below.")
                            .font(.caption)
                            .foregroundStyle(PhoneProofTheme.warning)
                    }
                }

                Section("Result") {
                    Picker("Status", selection: $status) {
                        ForEach(TestStatus.allCases) { item in
                            Text(item.displayLabel).tag(item)
                        }
                    }
                    TextField("Observed value (optional)", text: $actualValue)
                    TextField("Technician notes (optional)", text: $notes, axis: .vertical)
                        .lineLimit(3...6)
                }
            }
            .scrollContentBackground(.hidden)
            .background(PhoneProofTheme.canvas)
            .navigationTitle(result.testName)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        onSave(status, actualValue, notes)
                        dismiss()
                    }
                    .fontWeight(.semibold)
                }
            }
        }
    }
}
