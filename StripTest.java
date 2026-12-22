import java.util.List;
import org.mozilla.fenix.tabgroups.strip.redux.TabGroupsStripAction.*;
import org.mozilla.fenix.tabgroups.strip.redux.TabGroupsStripState.*;
import org.mozilla.fenix.tabgroups.strip.redux.TabGroupsStripReducer;

class StripTest {
    public static void main(String[] args) {
        var reducer = TabGroupsStripReducer.INSTANCE;
        var hidden = TabGroupStripHidden.INSTANCE;
        var tabs = List.of(new Tab("a", "https://example.org", "A", true),
                           new Tab("b", "https://example.com", "B", false));
        var visible = (TabGroupStripVisible) reducer.reduce(hidden,
                new TabGroupChanged("g", "Reading", tabs));
        assert visible.getGroupTitle().equals("Reading");
        assert visible.getFocusedTabId().equals("a");
        var switched = (TabGroupStripVisible) reducer.reduce(visible, new TabClicked("b"));
        assert switched.getFocusedTabId().equals("b");
        assert switched.getTabs().stream().filter(Tab::isFocused).count() == 1;
        assert visible.getFocusedTabId().equals("a");
        assert reducer.reduce(switched, TabGroupCleared.INSTANCE) == hidden;
        assert reducer.reduce(hidden, new TabClicked("a")) == hidden;
        System.out.println("7 compiled group strip assertions passed");
    }
}
