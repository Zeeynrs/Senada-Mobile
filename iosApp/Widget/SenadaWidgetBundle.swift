import SwiftUI
import WidgetKit

@main
struct SenadaWidgetBundle: WidgetBundle {
    var body: some Widget {
        SenadaNowPlayingWidget()
        SenadaDailyMixWidget()
    }
}
