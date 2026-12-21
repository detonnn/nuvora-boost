import XCTest
@testable import NuvoraBoost

final class NuvoraBoostTests: XCTestCase {
    func testFormattersHandleBytesAndPercent() {
        XCTAssertEqual(NuvoraFormatters.formatPercent(42.6), "43%")
        XCTAssertEqual(NuvoraFormatters.formatPercent(150), "100%")
        XCTAssertEqual(NuvoraFormatters.formatPercent(-5), "0%")
        XCTAssertFalse(NuvoraFormatters.formatBytes(1024 * 1024).isEmpty)
    }

    func testConsentDefaultsToDisabled() {
        let consent = AiConsentState()
        XCTAssertFalse(consent.isEnabled)
        XCTAssertFalse(consent.allowMetadataSharing)
        XCTAssertFalse(consent.includeSanitizedPaths)
    }

    func testValidatorRejectsInventedIdsStaleSizesTraversalAndMedia() {
        let doc = ScannableFileItem(id: "f_doc", url: URL(fileURLWithPath: "/tmp/a.pdf"), name: "a.pdf", relativePath: "a.pdf", sizeBytes: 5000, lastModified: nil, fileExtension: "pdf", isDirectory: false, categories: [.document], duplicateGroupHash: nil, classificationReason: "doc")
        let img = ScannableFileItem(id: "f_img", url: URL(fileURLWithPath: "/tmp/p.jpg"), name: "p.jpg", relativePath: "p.jpg", sizeBytes: 2000, lastModified: nil, fileExtension: "jpg", isDirectory: false, categories: [.other], duplicateGroupHash: nil, classificationReason: "img")
        let scan = StorageScanSummary(scannedAt: Date(), rootName: "Test", totalFilesInspected: 2, totalScannedBytes: 7000, excludedMediaCount: 0, emptyFoldersCount: 0, duplicateRedundantBytes: 0, durationSeconds: 0.1, items: [doc, img])

        let plan = IosAgentActionPlan(
            id: "p1", title: "Test", summary: "Test",
            actions: [
                IosAgentProposedAction(id: "1", type: .deleteFile, fileId: "f_fake", originalRelativePath: "fake.pdf", targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: 999999, lastModified: nil, reason: "fake", riskLevel: .high),
                IosAgentProposedAction(id: "2", type: .deleteFile, fileId: "f_doc", originalRelativePath: "a.pdf", targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: 123, lastModified: nil, reason: "stale", riskLevel: .medium),
                IosAgentProposedAction(id: "3", type: .deleteFile, fileId: "f_img", originalRelativePath: "p.jpg", targetName: nil, destinationRelativeFolder: nil, collisionResolvedName: nil, sizeBytes: 2000, lastModified: nil, reason: "media", riskLevel: .high),
                IosAgentProposedAction(id: "4", type: .moveFile, fileId: "f_doc", originalRelativePath: "a.pdf", targetName: "a.pdf", destinationRelativeFolder: "../escape", collisionResolvedName: nil, sizeBytes: 5000, lastModified: nil, reason: "evil", riskLevel: .high),
                IosAgentProposedAction(id: "5", type: .moveFile, fileId: "f_doc", originalRelativePath: "a.pdf", targetName: "a.pdf", destinationRelativeFolder: "Documents", collisionResolvedName: nil, sizeBytes: 5000, lastModified: nil, reason: "ok", riskLevel: .medium)
            ],
            rejectedReasons: []
        )

        let validated = IosAiActionValidator.validate(plan: plan, against: scan)
        XCTAssertEqual(validated.actions.count, 1)
        XCTAssertEqual(validated.actions.first?.id, "5")
        XCTAssertEqual(validated.rejectedReasons.count, 4)
    }

    func testCollisionSafeFilenameResolution() {
        let f1 = ScannableFileItem(id: "f_1", url: URL(fileURLWithPath: "/tmp/a.zip"), name: "a.zip", relativePath: "a.zip", sizeBytes: 4000, lastModified: nil, fileExtension: "zip", isDirectory: false, categories: [.archive], duplicateGroupHash: nil, classificationReason: "zip")
        let f2 = ScannableFileItem(id: "f_2", url: URL(fileURLWithPath: "/tmp/Archives/a.zip"), name: "a.zip", relativePath: "Archives/a.zip", sizeBytes: 4000, lastModified: nil, fileExtension: "zip", isDirectory: false, categories: [.archive], duplicateGroupHash: nil, classificationReason: "zip")
        let scan = StorageScanSummary(scannedAt: Date(), rootName: "Test", totalFilesInspected: 2, totalScannedBytes: 8000, excludedMediaCount: 0, emptyFoldersCount: 0, duplicateRedundantBytes: 0, durationSeconds: 0.1, items: [f1, f2])

        let plan = IosAgentActionPlan(id: "p2", title: "Move", summary: "Move", actions: [
            IosAgentProposedAction(id: "m1", type: .moveFile, fileId: "f_1", originalRelativePath: "a.zip", targetName: "a.zip", destinationRelativeFolder: "Archives", collisionResolvedName: nil, sizeBytes: 4000, lastModified: nil, reason: "org", riskLevel: .medium)
        ], rejectedReasons: [])

        let validated = IosAiActionValidator.validate(plan: plan, against: scan)
        XCTAssertEqual(validated.actions.first?.collisionResolvedName, "a (1).zip")
    }

    func testIndonesianPromptBuildsEmptyFolderPlan() {
        let emptyDir = ScannableFileItem(id: "f_dir", url: URL(fileURLWithPath: "/tmp/Empty"), name: "Empty", relativePath: "Empty", sizeBytes: 0, lastModified: nil, fileExtension: "", isDirectory: true, categories: [.emptyDirectory], duplicateGroupHash: nil, classificationReason: "empty")
        let scan = StorageScanSummary(scannedAt: Date(), rootName: "Test", totalFilesInspected: 0, totalScannedBytes: 0, excludedMediaCount: 0, emptyFoldersCount: 1, duplicateRedundantBytes: 0, durationSeconds: 0.1, items: [emptyDir])
        let validated = IosFolderOrganizerEngine.buildPlan(for: "Cari folder kosong", scan: scan)
        XCTAssertEqual(validated.actions.count, 1)
        XCTAssertEqual(validated.actions.first?.type, .deleteEmptyFolder)
    }

    func testComponentAwareContainmentPreventsPrefixBypass() {
        let root = URL(fileURLWithPath: "/tmp/nuvora_root")
        let inside = URL(fileURLWithPath: "/tmp/nuvora_root/sub/file.txt")
        let prefixTrick = URL(fileURLWithPath: "/tmp/nuvora_root2/file.txt")
        XCTAssertTrue(StorageScannerService.isStrictlyInside(url: inside, rootURL: root))
        XCTAssertFalse(StorageScannerService.isStrictlyInside(url: prefixTrick, rootURL: root))
    }

    func testStructuredJsonParserRejectsMalformedAndUnknownActions() {
        let doc = ScannableFileItem(id: "f_doc", url: URL(fileURLWithPath: "/tmp/doc.pdf"), name: "doc.pdf", relativePath: "doc.pdf", sizeBytes: 4096, lastModified: nil, fileExtension: "pdf", isDirectory: false, categories: [.document], duplicateGroupHash: nil, classificationReason: "doc")
        let scan = StorageScanSummary(scannedAt: Date(), rootName: "Test", totalFilesInspected: 1, totalScannedBytes: 4096, excludedMediaCount: 0, emptyFoldersCount: 0, duplicateRedundantBytes: 0, durationSeconds: 0.1, items: [doc])

        XCTAssertThrowsError(try GroqAiService.parseStructuredActionPlan(jsonText: "not json", against: scan))

        let json = """
        {"title":"AI Plan","summary":"Check","actions":[
          {"type":"SHELL_EXEC","fileId":"f_doc","reason":"bad"},
          {"type":"DELETE_FILE","fileId":"f_invented","reason":"fake"},
          {"type":"MOVE_FILE","fileId":"f_doc","destinationFolder":"Documents","reason":"organize"}
        ]}
        """
        let plan = try? GroqAiService.parseStructuredActionPlan(jsonText: json, against: scan)
        XCTAssertNotNil(plan)
        XCTAssertEqual(plan?.actions.count, 1)
        XCTAssertEqual(plan?.actions.first?.type, .moveFile)
        XCTAssertEqual(plan?.rejectedReasons.count, 2)
    }
}
