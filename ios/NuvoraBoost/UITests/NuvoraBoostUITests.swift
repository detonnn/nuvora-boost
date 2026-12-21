import XCTest

final class NuvoraBoostUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUpWithError() throws {
        continueAfterFailure = false
        app = XCUIApplication()
        app.launch()
    }

    func testStartupAndMainTabNavigation() {
        XCTAssertTrue(app.tabBars.buttons["Home"].waitForExistence(timeout: 5))
        app.tabBars.buttons["RAM"].tap()
        XCTAssertTrue(app.navigationBars["RAM"].waitForExistence(timeout: 3))

        app.tabBars.buttons["Storage"].tap()
        XCTAssertTrue(app.navigationBars["Storage"].waitForExistence(timeout: 3))
        XCTAssertTrue(app.buttons["Scan Sandbox"].exists)
        XCTAssertTrue(app.buttons["Choose Folder"].exists)

        app.tabBars.buttons["Battery"].tap()
        XCTAssertTrue(app.navigationBars["Battery"].waitForExistence(timeout: 3))

        app.tabBars.buttons["AI Agent"].tap()
        XCTAssertTrue(app.navigationBars["AI Agent"].waitForExistence(timeout: 3))
    }

    func testSettingsNavigationAndThemePicker() {
        app.tabBars.buttons["Home"].tap()
        if app.buttons["Settings"].waitForExistence(timeout: 3) {
            app.buttons["Settings"].tap()
            XCTAssertTrue(app.navigationBars["Settings"].waitForExistence(timeout: 3))
            XCTAssertTrue(app.buttons["Dark"].exists || app.segmentedControls.firstMatch.exists)
        }
    }

    func testAiActionCenterShowsQuickActionsAndSafeDefaults() {
        app.tabBars.buttons["AI Agent"].tap()
        XCTAssertTrue(app.buttons["Audio Sampah"].waitForExistence(timeout: 3))
        XCTAssertTrue(app.buttons["Folder Kosong"].exists)
        XCTAssertTrue(app.buttons["Rapihin Folder"].exists)
        XCTAssertTrue(app.buttons["File Duplikat"].exists)
    }
}
